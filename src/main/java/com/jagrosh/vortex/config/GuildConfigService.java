/*
 * Copyright 2016-2021 John Grosh (jagrosh).
 * Copyright 2026 Masaki Aida.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.jagrosh.vortex.config;

import java.util.EnumSet;
import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.automod.SpamRule;
import com.jagrosh.vortex.automod.Filter;
import com.jagrosh.vortex.database.Database;
import com.jagrosh.vortex.database.managers.AutomodManager;
import com.jagrosh.vortex.database.managers.FilterManager;
import com.jagrosh.vortex.database.managers.GuildSettingsDataManager.GuildSettings;
import com.jagrosh.vortex.database.managers.PunishmentManager;
import com.jagrosh.vortex.i18n.Language;
import com.jagrosh.vortex.i18n.MessageRef;
import com.jagrosh.vortex.utils.OtherUtil;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.EnumMap;
import java.util.Set;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;

/**
 * サーバーごとの設定の読み書き。値の検証をここで行い、スラッシュコマンドとWebの設定画面の両方がここを呼ぶ。
 * 検証に通らない値は {@link InvalidSettingException} で断り、何も保存しない。
 */
public class GuildConfigService
{
    // 自動レイドモードの発動条件に指定できる範囲
    public final static int MIN_RAID_JOINS = 2;
    public final static int MAX_RAID_JOINS = 1000;
    public final static int MIN_RAID_SECONDS = 2;
    public final static int MAX_RAID_SECONDS = 3600;
    // 重複の回数として指定できる上限
    public final static int MAX_DUPLICATE_THRESHOLD = 100;
    // 行数の上限として指定できる最大値。Discordのメッセージは最大4000文字
    public final static int MAX_LINES_LIMIT = 4000;
    // Botがログを書くのに、出力先のチャンネルで必要な権限
    public final static Permission[] LOG_CHANNEL_PERMISSIONS = {Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, 
            Permission.MESSAGE_EMBED_LINKS, Permission.MESSAGE_ATTACH_FILES, Permission.MESSAGE_HISTORY};
    private final static int MINUTES_PER_YEAR = 365*24*60;
    // 期限つきの処罰に指定できる最長の期間
    private final static int MAX_PUNISHMENT_MINUTES = 10*MINUTES_PER_YEAR;
    
    private final Vortex vortex;
    
    public GuildConfigService(Vortex vortex)
    {
        this.vortex = vortex;
    }
    
    /**
     * ログの種類。
     */
    public enum LogType
    {
        MOD("mod", "Moderation Logs"),
        MESSAGE("message", "Message Logs"),
        SERVER("server", "Server Logs"),
        VOICE("voice", "Voice Logs"),
        AVATAR("avatar", "Avatar Logs");
        
        /** 設定やAPIでの名前。文言のキー（log.&lt;key&gt;.name）にも使う */
        public final String key;
        /** コマンドの選択肢に出す英語の名前（選択肢は全サーバー共通なので、サーバーの言語にはできない） */
        public final String englishName;
        
        LogType(String key, String englishName)
        {
            this.key = key;
            this.englishName = englishName;
        }
        
        public static LogType of(String key)
        {
            for(LogType type: values())
                if(type.key.equals(key))
                    return type;
            throw new InvalidSettingException("unknownLogType", key);
        }
    }
    
    /**
     * @param action  処罰の種類（MUTE、KICK、SOFTBAN、SILENTBAN、BAN）
     * @param minutes MUTEとBANの期間（分）。0なら無期限。ほかの処罰では0
     */
    public record Punishment(int strikes, Action action, int minutes) {}
    
    public record FilterDefinition(String name, int strikes, String content) {}
    
    // ---- ログの出力先
    
    public TextChannel logChannel(Guild guild, LogType type)
    {
        GuildSettings settings = vortex.getDatabase().settings.getSettings(guild);
        return switch(type)
        {
            case MOD -> settings.getModLogChannel(guild);
            case MESSAGE -> settings.getMessageLogChannel(guild);
            case SERVER -> settings.getServerLogChannel(guild);
            case VOICE -> settings.getVoiceLogChannel(guild);
            case AVATAR -> settings.getAvatarLogChannel(guild);
        };
    }
    
    /**
     * @param channel 出力先。nullならそのログを止める
     */
    public void setLogChannel(Guild guild, LogType type, TextChannel channel)
    {
        if(channel != null)
        {
            if(!guild.getSelfMember().hasPermission(channel, LOG_CHANNEL_PERMISSIONS))
                throw new InvalidSettingException("logChannelPermissions", channel.getAsMention());
            if(type == LogType.MOD && !guild.getSelfMember().hasPermission(Permission.VIEW_AUDIT_LOGS))
                throw new InvalidSettingException("logAuditPermission");
        }
        var settings = vortex.getDatabase().settings;
        switch(type)
        {
            case MOD -> settings.setModLogChannel(guild, channel);
            case MESSAGE -> settings.setMessageLogChannel(guild, channel);
            case SERVER -> settings.setServerLogChannel(guild, channel);
            case VOICE -> settings.setVoiceLogChannel(guild, channel);
            case AVATAR -> settings.setAvatarLogChannel(guild, channel);
        }
        if(type == LogType.MOD && channel != null)
            vortex.getModLogger().setNeedUpdate(guild);
    }
    
    // ---- ロールとタイムゾーン
    
    public void setModeratorRole(Guild guild, Role role)
    {
        vortex.getDatabase().settings.setModeratorRole(guild, role);
    }
    
    public void setMutedRole(Guild guild, Role role)
    {
        vortex.getDatabase().settings.setMutedRole(guild, role);
    }
    
    /**
     * @param zoneId Asia/Tokyo のようなタイムゾーンのID。nullか空なら既定に戻す
     * @return 設定したタイムゾーン。既定に戻したときはnull
     */
    public ZoneId setTimezone(Guild guild, String zoneId)
    {
        if(zoneId == null || zoneId.isBlank())
        {
            vortex.getDatabase().settings.setTimezone(guild, null);
            return null;
        }
        try
        {
            ZoneId zone = ZoneId.of(zoneId.trim());
            vortex.getDatabase().settings.setTimezone(guild, zone);
            return zone;
        }
        catch(DateTimeException invalidZone)
        {
            throw new InvalidSettingException("invalidTimezone", zoneId);
        }
    }
    
    // ---- 言語
    
    /**
     * @return このサーバーでBotが返す文の言語（サーバーが選んでいなければ、Botの既定の言語）
     */
    public Language language(Guild guild)
    {
        return vortex.localizer(guild).language();
    }
    
    /**
     * @param language Botが返す文の言語。nullならBotの既定の言語に戻す
     */
    public void setLanguage(Guild guild, Language language)
    {
        vortex.getDatabase().settings.setLanguage(guild, language);
    }
    
    // ---- AutoMod
    
    public AutomodConfig automod(Guild guild)
    {
        return AutomodConfig.from(vortex.getDatabase().automod.getSettings(guild));
    }
    
    public void setAutomod(Guild guild, AutomodConfig config)
    {
        validate(config);
        // ストライクを与える検査は、処罰が1つも設定されていないと何も起きないので、新しく有効にはさせない。
        // 既に有効な検査の値の変更・無効化と、ストライクを与えない設定の変更は、処罰が無くてもできる
        if(enablesStrikeCheck(automod(guild), config) && !vortex.getDatabase().actions.hasPunishments(guild))
            throw new InvalidSettingException("automodNeedsPunishment");
        AutomodManager automod = vortex.getDatabase().automod;
        automod.setInviteStrikes(guild, config.inviteStrikes());
        automod.setRefStrikes(guild, config.referralStrikes());
        automod.setCopypastaStrikes(guild, config.copypastaStrikes());
        automod.setEveryoneStrikes(guild, config.everyoneStrikes());
        automod.setMaxLines(guild, config.maxLines());
        automod.setMaxMentions(guild, config.maxMentions());
        automod.setMaxRoleMentions(guild, config.maxRoleMentions());
        automod.setDupeSettings(guild, config.duplicateStrikes(), config.duplicateDeleteThreshold(), config.duplicateStrikeThreshold());
        automod.setDehoistChar(guild, config.dehoistCharacter().isEmpty() ? (char)0 : config.dehoistCharacter().charAt(0));
        automod.setAutoRaidMode(guild, config.raidJoins(), config.raidSeconds());
        automod.setResolveUrls(guild, config.resolveLinks());
    }
    
    /**
     * @return current では無効だった、ストライクを与える検査が、changed で有効になっていればtrue
     */
    private static boolean enablesStrikeCheck(AutomodConfig current, AutomodConfig changed)
    {
        return (current.inviteStrikes() == 0 && changed.inviteStrikes() > 0)
                || (current.referralStrikes() == 0 && changed.referralStrikes() > 0)
                || (current.copypastaStrikes() == 0 && changed.copypastaStrikes() > 0)
                || (current.everyoneStrikes() == 0 && changed.everyoneStrikes() > 0)
                || (current.maxLines() == 0 && changed.maxLines() > 0)
                || (current.maxMentions() == 0 && changed.maxMentions() > 0)
                || (current.maxRoleMentions() == 0 && changed.maxRoleMentions() > 0)
                || (current.duplicateStrikes() == 0 && changed.duplicateStrikes() > 0);
    }
    
    private void validate(AutomodConfig config)
    {
        requireRange("inviteStrikes", config.inviteStrikes(), 0, AutomodManager.MAX_STRIKES);
        requireRange("referralStrikes", config.referralStrikes(), 0, AutomodManager.MAX_STRIKES);
        requireRange("copypastaStrikes", config.copypastaStrikes(), 0, AutomodManager.MAX_STRIKES);
        requireRange("everyoneStrikes", config.everyoneStrikes(), 0, AutomodManager.MAX_STRIKES);
        requireRange("maxLines", config.maxLines(), 0, MAX_LINES_LIMIT);
        if(config.maxMentions() != 0)
            requireRange("maxMentions", config.maxMentions(), AutomodManager.MENTION_MINIMUM, Short.MAX_VALUE);
        if(config.maxRoleMentions() != 0)
            requireRange("maxRoleMentions", config.maxRoleMentions(), AutomodManager.ROLE_MENTION_MINIMUM, Short.MAX_VALUE);
        
        boolean duplicatesDisabled = config.duplicateStrikes() == 0 && config.duplicateDeleteThreshold() == 0 && config.duplicateStrikeThreshold() == 0;
        if(!duplicatesDisabled)
        {
            requireRange("duplicateStrikes", config.duplicateStrikes(), 1, AutomodManager.MAX_STRIKES);
            requireRange("duplicateDeleteThreshold", config.duplicateDeleteThreshold(), 1, MAX_DUPLICATE_THRESHOLD);
            requireRange("duplicateStrikeThreshold", config.duplicateStrikeThreshold(), 1, MAX_DUPLICATE_THRESHOLD);
        }
        
        String dehoist = config.dehoistCharacter();
        if(dehoist == null || (!dehoist.isEmpty() && (dehoist.length() != 1 || new String(OtherUtil.DEHOIST_ORIGINAL).indexOf(dehoist.charAt(0)) == -1)))
            throw new InvalidSettingException("invalidDehoistCharacter", OtherUtil.DEHOIST_JOINED);
        
        boolean raidDisabled = config.raidJoins() == 0 && config.raidSeconds() == 0;
        if(!raidDisabled)
        {
            requireRange("raidJoins", config.raidJoins(), MIN_RAID_JOINS, MAX_RAID_JOINS);
            requireRange("raidSeconds", config.raidSeconds(), MIN_RAID_SECONDS, MAX_RAID_SECONDS);
        }
        
        if(config.resolveLinks() && !vortex.getAutoMod().canResolveLinks())
            throw new InvalidSettingException("linkResolverUnavailable");
    }
    
    // ---- 追加の検査
    
    /**
     * @return 全部の追加の検査と、その設定。無効な検査は SpamRuleSetting.DISABLED
     */
    public Map<SpamRule, SpamRuleSetting> spamRules(Guild guild)
    {
        Map<SpamRule, SpamRuleSetting> enabled = vortex.getDatabase().spamRules.getRules(guild);
        Map<SpamRule, SpamRuleSetting> all = new EnumMap<>(SpamRule.class);
        for(SpamRule rule: SpamRule.values())
            all.put(rule, enabled.getOrDefault(rule, SpamRuleSetting.DISABLED));
        return all;
    }
    
    public void setSpamRule(Guild guild, SpamRule rule, SpamRuleSetting setting)
    {
        SpamRuleSetting normalized = normalized(rule, setting);
        boolean wasEnabled = vortex.getDatabase().spamRules.getRules(guild).containsKey(rule);
        if(normalized.isEnabled() && !wasEnabled && !vortex.getDatabase().actions.hasPunishments(guild))
            throw new InvalidSettingException("automodNeedsPunishment");
        vortex.getDatabase().spamRules.setRule(guild, rule, normalized);
    }
    
    /**
     * 追加の検査の設定を、渡された内容で置き換える。渡されなかった検査は変えない。
     */
    public void setSpamRules(Guild guild, Map<SpamRule, SpamRuleSetting> settings)
    {
        // 途中まで保存して止まらないよう、先に全部を検証する
        settings.forEach(GuildConfigService::normalized);
        settings.forEach((rule, setting) -> setSpamRule(guild, rule, setting));
    }
    
    /**
     * @return 検証した設定。無効にする設定と、上限の無い検査では、上限を0にそろえる
     */
    private static SpamRuleSetting normalized(SpamRule rule, SpamRuleSetting setting)
    {
        requireRange("strikes", setting.strikes(), 0, AutomodManager.MAX_STRIKES);
        if(!setting.isEnabled())
            return SpamRuleSetting.DISABLED;
        if(!rule.hasLimit())
            return new SpamRuleSetting(0, setting.strikes());
        requireRange("spamLimit", setting.limit(), rule.minLimit, rule.maxLimit);
        return setting;
    }
    
    // ---- 認証
    
    // 認証に通った人の誰でも受け取れるロールに、持たせてはいけない権限
    private final static Set<Permission> PERMISSIONS_NOT_FOR_VERIFIED_ROLE = EnumSet.of(Permission.ADMINISTRATOR, Permission.MANAGE_SERVER, 
            Permission.MANAGE_CHANNEL, Permission.MANAGE_ROLES, Permission.MANAGE_WEBHOOKS, Permission.BAN_MEMBERS, Permission.KICK_MEMBERS, 
            Permission.MODERATE_MEMBERS, Permission.MESSAGE_MANAGE, Permission.MANAGE_THREADS, Permission.NICKNAME_MANAGE, 
            Permission.MESSAGE_MENTION_EVERYONE, Permission.VIEW_AUDIT_LOGS);
    
    /**
     * @param role 認証に通った人に付けるロール。nullなら認証を無効にする
     */
    public void setVerificationRole(Guild guild, Role role)
    {
        if(role == null)
        {
            vortex.getDatabase().verificationRoles.setRoleId(guild, 0L);
            return;
        }
        if(!vortex.getWebConfig().enabled())
            throw new InvalidSettingException("verificationNeedsWeb");
        if(role.isPublicRole() || role.isManaged())
            throw new InvalidSettingException("verificationRoleNotAssignable", role.getName());
        if(!guild.getSelfMember().canInteract(role))
            throw new InvalidSettingException("verificationRoleAboveBot", role.getName());
        if(PERMISSIONS_NOT_FOR_VERIFIED_ROLE.stream().anyMatch(role::hasPermission))
            throw new InvalidSettingException("verificationRoleTooPowerful", role.getName());
        vortex.getDatabase().verificationRoles.setRoleId(guild, role.getIdLong());
    }
    
    // ---- 処罰
    
    public List<Punishment> punishments(Guild guild)
    {
        return vortex.getDatabase().actions.getAllPunishments(guild).stream()
                .map(punishment -> new Punishment(punishment.numStrikes, baseAction(punishment.action), punishment.time))
                .sorted((a, b) -> Integer.compare(a.strikes(), b.strikes()))
                .collect(Collectors.toList());
    }
    
    public void setPunishment(Guild guild, Punishment punishment)
    {
        validate(punishment);
        PunishmentManager actions = vortex.getDatabase().actions;
        boolean replacing = actions.getAllPunishments(guild).stream().anyMatch(existing -> existing.numStrikes == punishment.strikes());
        if(!replacing && actions.getAllPunishments(guild).size() >= PunishmentManager.MAX_SET)
            throw new InvalidSettingException("tooManyPunishments", PunishmentManager.MAX_SET);
        actions.setAction(guild, punishment.strikes(), punishment.action(), punishment.minutes());
    }
    
    public void removePunishment(Guild guild, int strikes)
    {
        vortex.getDatabase().actions.removeAction(guild, strikes);
    }
    
    /**
     * 処罰の一覧を、渡された内容で置き換える。
     */
    public void replacePunishments(Guild guild, List<Punishment> punishments)
    {
        punishments.forEach(GuildConfigService::validate);
        Set<Integer> strikeCounts = punishments.stream().map(Punishment::strikes).collect(Collectors.toSet());
        if(strikeCounts.size() != punishments.size())
            throw new InvalidSettingException("duplicatePunishmentStrikes");
        if(punishments.size() > PunishmentManager.MAX_SET)
            throw new InvalidSettingException("tooManyPunishments", PunishmentManager.MAX_SET);
        PunishmentManager actions = vortex.getDatabase().actions;
        actions.getAllPunishments(guild).stream()
                .filter(existing -> !strikeCounts.contains(existing.numStrikes))
                .forEach(existing -> actions.removeAction(guild, existing.numStrikes));
        punishments.forEach(punishment -> actions.setAction(guild, punishment.strikes(), punishment.action(), punishment.minutes()));
    }
    
    private static void validate(Punishment punishment)
    {
        requireRange("strikes", punishment.strikes(), 1, PunishmentManager.MAX_STRIKES);
        if(punishment.action() == null)
            throw new InvalidSettingException("actionRequired");
        boolean timed = punishment.action() == Action.MUTE || punishment.action() == Action.BAN;
        switch(punishment.action())
        {
            case MUTE, BAN, KICK, SOFTBAN, SILENTBAN -> {}
            default -> throw new InvalidSettingException("invalidAction", punishment.action());
        }
        requireRange("time", punishment.minutes(), 0, timed ? MAX_PUNISHMENT_MINUTES : 0);
    }
    
    /**
     * DBでは期限つきの処罰を TEMPMUTE・TEMPBAN として持つ。外に見せるときは MUTE・BAN と期間の組にそろえる。
     */
    private static Action baseAction(Action stored)
    {
        return switch(stored)
        {
            case TEMPMUTE -> Action.MUTE;
            case TEMPBAN -> Action.BAN;
            default -> stored;
        };
    }
    
    // ---- フィルター
    
    public List<FilterDefinition> filters(Guild guild)
    {
        return vortex.getDatabase().filters.getFilters(guild).stream()
                .map(filter -> new FilterDefinition(filter.name, filter.strikes, filter.printContent()))
                .collect(Collectors.toList());
    }
    
    public Filter addFilter(Guild guild, FilterDefinition definition)
    {
        Filter filter = parse(definition);
        if(!vortex.getDatabase().filters.addFilter(guild, filter))
            throw new InvalidSettingException("filterRejected");
        return filter;
    }
    
    /**
     * @return 削除したフィルター。その名前のフィルターが無ければnull
     */
    public Filter removeFilter(Guild guild, String name)
    {
        return vortex.getDatabase().filters.deleteFilter(guild, name);
    }
    
    /**
     * フィルターの一覧を、渡された内容で置き換える。
     */
    public void replaceFilters(Guild guild, List<FilterDefinition> definitions)
    {
        // 既存を消してから入れ直すので、入れ直しが必ず成功することを、消す前に全部確かめる
        if(definitions.size() > FilterManager.MAX_FILTERS)
            throw new InvalidSettingException("tooManyFilters", FilterManager.MAX_FILTERS);
        Set<String> shortnames = new HashSet<>();
        for(FilterDefinition definition: definitions)
        {
            parse(definition);
            String shortname = FilterManager.shortnameOf(definition.name());
            if(shortname.isEmpty())
                throw new InvalidSettingException("filterNameEmpty", definition.name());
            if(!shortnames.add(shortname))
                throw new InvalidSettingException("filterNameDuplicate", definition.name());
        }
        Database db = vortex.getDatabase();
        db.filters.getFilters(guild).forEach(existing -> db.filters.deleteFilter(guild, existing.name));
        definitions.forEach(definition -> addFilter(guild, definition));
    }
    
    private static Filter parse(FilterDefinition definition)
    {
        if(definition.name() == null || definition.content() == null)
            throw new InvalidSettingException("filterIncomplete");
        try
        {
            return Filter.parseFilter(definition.name().trim(), definition.strikes(), definition.content());
        }
        catch(IllegalArgumentException invalidFilter)
        {
            throw new InvalidSettingException("filterInvalid", invalidFilter.getMessage());
        }
    }
    
    // ---- AutoModの対象外
    
    public List<Role> ignoredRoles(Guild guild)
    {
        return vortex.getDatabase().ignores.getIgnoredRoles(guild);
    }
    
    public List<GuildChannel> ignoredChannels(Guild guild)
    {
        return vortex.getDatabase().ignores.getIgnoredChannels(guild);
    }
    
    /**
     * AutoModの対象外にするロールとチャンネルを、渡された内容で置き換える。
     */
    public void replaceIgnores(Guild guild, List<Role> roles, List<GuildChannel> channels)
    {
        var ignores = vortex.getDatabase().ignores;
        Set<Role> wantedRoles = new HashSet<>(roles);
        Set<GuildChannel> wantedChannels = new HashSet<>(channels);
        ignoredRoles(guild).stream().filter(role -> !wantedRoles.contains(role)).forEach(ignores::unignore);
        ignoredChannels(guild).stream().filter(channel -> !wantedChannels.contains(channel)).forEach(ignores::unignore);
        wantedRoles.forEach(ignores::ignore);
        wantedChannels.forEach(ignores::ignore);
    }
    
    // ---- 招待の許可
    
    public List<Long> inviteWhitelist(Guild guild)
    {
        return vortex.getDatabase().inviteWhitelist.readWhitelist(guild);
    }
    
    /**
     * 招待リンクを貼ってよいサーバーのIDを、渡された内容で置き換える。
     */
    public void replaceInviteWhitelist(Guild guild, List<Long> guildIds)
    {
        var whitelist = vortex.getDatabase().inviteWhitelist;
        Set<Long> wanted = new HashSet<>(guildIds);
        List<Long> current = whitelist.readWhitelist(guild);
        current.stream().filter(id -> !wanted.contains(id)).forEach(id -> whitelist.removeFromWhitelist(guild, id));
        wanted.stream().filter(id -> !current.contains(id)).forEach(id -> whitelist.addToWhitelist(guild, id));
    }
    
    /**
     * @param name 設定項目の名前の文のキー（settingName. の後ろの部分）
     */
    private static void requireRange(String name, int value, int min, int max)
    {
        if(value < min || value > max)
            throw new InvalidSettingException(min == max ? "mustBe" : "outOfRange", new MessageRef("settingName." + name), min, max);
    }
}
