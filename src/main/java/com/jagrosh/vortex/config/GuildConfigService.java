/*
 * Copyright 2018 John Grosh (jagrosh).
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

import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.automod.Filter;
import com.jagrosh.vortex.database.Database;
import com.jagrosh.vortex.database.managers.AutomodManager;
import com.jagrosh.vortex.database.managers.FilterManager;
import com.jagrosh.vortex.database.managers.GuildSettingsDataManager.GuildSettings;
import com.jagrosh.vortex.database.managers.PunishmentManager;
import com.jagrosh.vortex.utils.OtherUtil;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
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
        
        public final String key, title;
        
        LogType(String key, String title)
        {
            this.key = key;
            this.title = title;
        }
        
        public static LogType of(String key)
        {
            for(LogType type: values())
                if(type.key.equals(key))
                    return type;
            throw new InvalidSettingException("Unknown log type `"+key+"`");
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
                throw new InvalidSettingException("logChannelPermissions", "I am missing the necessary permissions (View Channel, Send Messages, Embed Links, "
                        + "Attach Files, and Read Message History) in "+channel.getAsMention()+"!");
            if(type == LogType.MOD && !guild.getSelfMember().hasPermission(Permission.VIEW_AUDIT_LOGS))
                throw new InvalidSettingException("logAuditPermission", "I need the View Audit Log permission to write Moderation Logs.");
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
            throw new InvalidSettingException("invalidTimezone", "`"+zoneId+"` is not a valid timezone!");
        }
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
            throw new InvalidSettingException("automodNeedsPunishment", "Automod checks cannot be enabled without first setting at least one punishment.");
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
        requireRange("Invite strikes", config.inviteStrikes(), 0, AutomodManager.MAX_STRIKES);
        requireRange("Referral strikes", config.referralStrikes(), 0, AutomodManager.MAX_STRIKES);
        requireRange("Copypasta strikes", config.copypastaStrikes(), 0, AutomodManager.MAX_STRIKES);
        requireRange("Everyone strikes", config.everyoneStrikes(), 0, AutomodManager.MAX_STRIKES);
        requireRange("Maximum lines", config.maxLines(), 0, MAX_LINES_LIMIT);
        if(config.maxMentions() != 0)
            requireRange("Maximum mentions", config.maxMentions(), AutomodManager.MENTION_MINIMUM, Short.MAX_VALUE);
        if(config.maxRoleMentions() != 0)
            requireRange("Maximum role mentions", config.maxRoleMentions(), AutomodManager.ROLE_MENTION_MINIMUM, Short.MAX_VALUE);
        
        boolean duplicatesDisabled = config.duplicateStrikes() == 0 && config.duplicateDeleteThreshold() == 0 && config.duplicateStrikeThreshold() == 0;
        if(!duplicatesDisabled)
        {
            requireRange("Duplicate strikes", config.duplicateStrikes(), 1, AutomodManager.MAX_STRIKES);
            requireRange("Duplicate delete threshold", config.duplicateDeleteThreshold(), 1, MAX_DUPLICATE_THRESHOLD);
            requireRange("Duplicate strike threshold", config.duplicateStrikeThreshold(), 1, MAX_DUPLICATE_THRESHOLD);
        }
        
        String dehoist = config.dehoistCharacter();
        if(dehoist == null || (!dehoist.isEmpty() && (dehoist.length() != 1 || new String(OtherUtil.DEHOIST_ORIGINAL).indexOf(dehoist.charAt(0)) == -1)))
            throw new InvalidSettingException("Provided symbol must be one character of the following: "+OtherUtil.DEHOIST_JOINED);
        
        boolean raidDisabled = config.raidJoins() == 0 && config.raidSeconds() == 0;
        if(!raidDisabled)
        {
            requireRange("Auto raid mode joins", config.raidJoins(), MIN_RAID_JOINS, MAX_RAID_JOINS);
            requireRange("Auto raid mode seconds", config.raidSeconds(), MIN_RAID_SECONDS, MAX_RAID_SECONDS);
        }
        
        if(config.resolveLinks() && !vortex.getAutoMod().canResolveLinks())
            throw new InvalidSettingException("linkResolverUnavailable", "Link resolving is not set up on this bot (`url-resolver` in the configuration).");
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
            throw new InvalidSettingException("tooManyPunishments", "This server already has "+PunishmentManager.MAX_SET+" punishments set up; please remove some before adding more.");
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
            throw new InvalidSettingException("duplicatePunishmentStrikes", "Each number of strikes can only have one punishment.");
        if(punishments.size() > PunishmentManager.MAX_SET)
            throw new InvalidSettingException("tooManyPunishments", "At most "+PunishmentManager.MAX_SET+" punishments can be set.");
        PunishmentManager actions = vortex.getDatabase().actions;
        actions.getAllPunishments(guild).stream()
                .filter(existing -> !strikeCounts.contains(existing.numStrikes))
                .forEach(existing -> actions.removeAction(guild, existing.numStrikes));
        punishments.forEach(punishment -> actions.setAction(guild, punishment.strikes(), punishment.action(), punishment.minutes()));
    }
    
    private static void validate(Punishment punishment)
    {
        requireRange("Strikes", punishment.strikes(), 1, PunishmentManager.MAX_STRIKES);
        if(punishment.action() == null)
            throw new InvalidSettingException("Please choose an action.");
        boolean timed = punishment.action() == Action.MUTE || punishment.action() == Action.BAN;
        switch(punishment.action())
        {
            case MUTE, BAN, KICK, SOFTBAN, SILENTBAN -> {}
            default -> throw new InvalidSettingException("`"+punishment.action()+"` cannot be used as a punishment.");
        }
        requireRange("Time", punishment.minutes(), 0, timed ? MAX_PUNISHMENT_MINUTES : 0);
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
            throw new InvalidSettingException("filterRejected", "Filter name contains no alphanumeric characters, too many filters exist, or filter with the same name already exists!");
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
            throw new InvalidSettingException("tooManyFilters", "At most "+FilterManager.MAX_FILTERS+" filters can be set.");
        Set<String> shortnames = new HashSet<>();
        for(FilterDefinition definition: definitions)
        {
            parse(definition);
            String shortname = FilterManager.shortnameOf(definition.name());
            if(shortname.isEmpty())
                throw new InvalidSettingException("filterNameEmpty", "Filter name `"+definition.name()+"` must contain at least one letter or digit.");
            if(!shortnames.add(shortname))
                throw new InvalidSettingException("filterNameDuplicate", "Two filters have the same name `"+definition.name()+"`.");
        }
        Database db = vortex.getDatabase();
        db.filters.getFilters(guild).forEach(existing -> db.filters.deleteFilter(guild, existing.name));
        definitions.forEach(definition -> addFilter(guild, definition));
    }
    
    private static Filter parse(FilterDefinition definition)
    {
        if(definition.name() == null || definition.content() == null)
            throw new InvalidSettingException("filterIncomplete", "A filter needs a name and words to filter.");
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
    
    private static void requireRange(String name, int value, int min, int max)
    {
        if(value < min || value > max)
            throw new InvalidSettingException("outOfRange", min == max ? name+" must be "+min+"." : name+" must be between "+min+" and "+max+".");
    }
}
