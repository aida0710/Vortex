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
package com.jagrosh.vortex.web;

import java.util.EnumMap;
import com.jagrosh.vortex.config.SpamRuleSetting;
import com.jagrosh.vortex.automod.SpamRule;
import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.config.AutomodConfig;
import com.jagrosh.vortex.config.GuildConfigService;
import com.jagrosh.vortex.config.GuildConfigService.FilterDefinition;
import com.jagrosh.vortex.config.GuildConfigService.LogType;
import com.jagrosh.vortex.config.GuildConfigService.Punishment;
import com.jagrosh.vortex.config.InvalidSettingException;
import com.jagrosh.vortex.i18n.Language;
import com.jagrosh.vortex.database.managers.GuildSettingsDataManager.GuildSettings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;

/**
 * Webの設定画面に返す・画面から受け取る設定の形と、その組み立て。
 * IDは文字列で受け渡す（JavaScriptの数値では64ビットの値を正確に持てないため）。
 */
public class GuildConfigApi
{
    private final Vortex vortex;
    private final GuildConfigService config;
    
    public GuildConfigApi(Vortex vortex)
    {
        this.vortex = vortex;
        this.config = vortex.getGuildConfigService();
    }
    
    /**
     * @return 検証と保存を行う処理層。形の変換が要らない設定は、ここへ直接渡す
     */
    public GuildConfigService config()
    {
        return config;
    }
    
    public record GuildSummary(String id, String name, String iconUrl, int memberCount) {}
    
    /**
     * @param type          TEXT、VOICE、FORUM、CATEGORY など
     * @param canHoldLog    ログの出力先に選べるならtrue（テキストチャンネルで、Botに必要な権限がある）
     */
    public record ChannelOption(String id, String name, String type, boolean canHoldLog) {}
    
    /**
     * @param color #rrggbb の形。色が無ければnull
     */
    public record RoleOption(String id, String name, String color) {}
    
    /**
     * @param logChannels ログの種類（mod、message、server、voice、avatar）から出力先のチャンネルIDへの対応。出していない種類は入れない
     * @param timezone    Asia/Tokyo のようなタイムゾーンのID
     * @param botLanguage Botがこのサーバーで返す文の言語のコード（設定画面の表示の言語とは別）。nullなら変えない
     */
    public record GeneralConfig(String moderatorRoleId, String mutedRoleId, String timezone, String botLanguage, Map<String,String> logChannels) {}
    
    /**
     * @param action MUTE、KICK、SOFTBAN、SILENTBAN、BAN
     */
    public record PunishmentConfig(int strikes, String action, int minutes) {}
    
    public record IgnoreConfig(List<String> roleIds, List<String> channelIds) {}
    
    /**
     * @param mutedRoleFallbackName ミュートロールが未設定のときに代わりに使う「Muted」という名前のロールの名前。無ければnull（タイムアウトを使う）
     * @param canResolveLinks リンクのリダイレクト先を調べる機能を、このBotで使えるならtrue
     * @param raidMode        いまレイドモード中ならtrue
     * @param spamRules       追加の検査の名前（SpamRule の key）から、その設定への対応。全部の検査が入る
     */
    public record GuildConfig(GuildSummary guild, List<ChannelOption> channels, List<RoleOption> roles,
            GeneralConfig general, AutomodConfig automod, List<PunishmentConfig> punishments, List<FilterDefinition> filters,
            IgnoreConfig ignores, List<String> inviteWhitelist, String mutedRoleFallbackName, boolean canResolveLinks, boolean raidMode,
            Map<String,SpamRuleSetting> spamRules) {}
    
    /**
     * @return その利用者が設定を変更できるサーバー（Botが入っていて、利用者が「サーバー管理」の権限を持つ）
     */
    public List<GuildSummary> manageableGuilds(long userId)
    {
        return vortex.getShardManager().getGuildCache().stream()
                .filter(guild -> canManage(guild, userId))
                .map(GuildConfigApi::summarize)
                .collect(Collectors.toList());
    }
    
    /**
     * @return 利用者が設定を変更できるサーバー。Botが入っていない、または権限が無ければnull
     */
    public Guild manageableGuild(String guildId, long userId)
    {
        Guild guild;
        try
        {
            guild = vortex.getShardManager().getGuildById(guildId);
        }
        catch(NumberFormatException notAnId)
        {
            return null;
        }
        return guild != null && canManage(guild, userId) ? guild : null;
    }
    
    private static boolean canManage(Guild guild, long userId)
    {
        Member member = guild.getMemberById(userId);
        return member != null && member.hasPermission(Permission.MANAGE_SERVER);
    }
    
    /**
     * @param viewer 設定を見ている利用者。チャンネルの一覧は、この人が見られるチャンネルに絞る
     *               （「サーバー管理」の権限だけでは、非公開チャンネルは見えない）
     */
    public GuildConfig read(Guild guild, Member viewer)
    {
        GuildSettings settings = vortex.getDatabase().settings.getSettings(guild);
        Map<String,String> logChannels = new LinkedHashMap<>();
        for(LogType type: LogType.values())
        {
            TextChannel channel = config.logChannel(guild, type);
            if(channel != null)
                logChannels.put(type.key, channel.getId());
        }
        Role moderatorRole = settings.getModeratorRole(guild);
        Role mutedRole = settings.getConfiguredMutedRole(guild);
        Role mutedRoleInUse = settings.getMutedRole(guild);
        GeneralConfig general = new GeneralConfig(moderatorRole == null ? null : moderatorRole.getId(), 
                mutedRole == null ? null : mutedRole.getId(), settings.getTimezone().getId(), config.language(guild).code, logChannels);
        
        List<ChannelOption> channels = guild.getChannels().stream()
                .filter(channel -> viewer.hasPermission(channel, Permission.VIEW_CHANNEL))
                .map(channel -> new ChannelOption(channel.getId(), channel.getName(), channel.getType().name(), 
                        channel instanceof TextChannel text && guild.getSelfMember().hasPermission(text, GuildConfigService.LOG_CHANNEL_PERMISSIONS)))
                .collect(Collectors.toList());
        List<RoleOption> roles = guild.getRoles().stream()
                .filter(role -> !role.isPublicRole())
                .map(role -> new RoleOption(role.getId(), role.getName(), 
                        role.getColors().getPrimary() == null ? null : String.format("#%06x", role.getColors().getPrimaryRaw() & 0xFFFFFF)))
                .collect(Collectors.toList());
        List<PunishmentConfig> punishments = config.punishments(guild).stream()
                .map(punishment -> new PunishmentConfig(punishment.strikes(), punishment.action().name(), punishment.minutes()))
                .collect(Collectors.toList());
        IgnoreConfig ignores = new IgnoreConfig(
                config.ignoredRoles(guild).stream().map(Role::getId).collect(Collectors.toList()),
                config.ignoredChannels(guild).stream().map(GuildChannel::getId).collect(Collectors.toList()));
        Map<String,SpamRuleSetting> spamRules = new LinkedHashMap<>();
        config.spamRules(guild).forEach((rule, setting) -> spamRules.put(rule.key, setting));
        return new GuildConfig(summarize(guild), channels, roles, general, config.automod(guild), punishments, config.filters(guild), ignores,
                config.inviteWhitelist(guild).stream().map(String::valueOf).collect(Collectors.toList()),
                mutedRole == null && mutedRoleInUse != null ? mutedRoleInUse.getName() : null,
                vortex.getAutoMod().canResolveLinks(), settings.isInRaidMode(), spamRules);
    }
    
    public void writeGeneral(Guild guild, GeneralConfig general)
    {
        // 先に全部の値を確かめてから保存する（途中まで保存して失敗、を避ける）
        Role moderatorRole = roleOrNull(guild, general.moderatorRoleId());
        Role mutedRole = roleOrNull(guild, general.mutedRoleId());
        Map<LogType,TextChannel> logChannels = new LinkedHashMap<>();
        Map<String,String> requested = general.logChannels() == null ? Map.of() : general.logChannels();
        for(LogType type: LogType.values())
        {
            String channelId = requested.get(type.key);
            TextChannel channel = channelId == null || channelId.isEmpty() ? null : guild.getTextChannelById(channelId);
            if(channelId != null && !channelId.isEmpty() && channel == null)
                throw new InvalidSettingException("entityMissing");
            logChannels.put(type, channel);
        }
        
        Language botLanguage = general.botLanguage() == null ? null : Language.ofCode(general.botLanguage());
        if(general.botLanguage() != null && botLanguage == null)
            throw new InvalidSettingException("unknownLanguage", general.botLanguage());
        
        config.setTimezone(guild, general.timezone());
        if(botLanguage != null)
            config.setLanguage(guild, botLanguage);
        config.setModeratorRole(guild, moderatorRole);
        config.setMutedRole(guild, mutedRole);
        logChannels.forEach((type, channel) -> 
        {
            // 変えていない出力先は、権限の検査をやり直さない（権限が足りなくなったチャンネルがあると、ほかの設定まで保存できなくなる）
            if(!Objects.equals(config.logChannel(guild, type), channel))
                config.setLogChannel(guild, type, channel);
        });
    }
    
    /**
     * @param rule 追加の検査の名前（SpamRule の key）
     */
    public record SpamRuleConfig(String rule, int limit, int strikes) {}
    
    /**
     * @param settings 変える検査の設定。入っていない検査は変えない
     */
    public void writeSpamRules(Guild guild, List<SpamRuleConfig> settings)
    {
        Map<SpamRule,SpamRuleSetting> parsed = new EnumMap<>(SpamRule.class);
        for(SpamRuleConfig setting: settings)
        {
            SpamRule rule = SpamRule.ofKey(setting.rule());
            if(rule == null)
                throw new InvalidSettingException("unknownSpamRule", setting.rule());
            parsed.put(rule, new SpamRuleSetting(setting.limit(), setting.strikes()));
        }
        config.setSpamRules(guild, parsed);
    }
    
    public void writePunishments(Guild guild, List<PunishmentConfig> punishments)
    {
        List<Punishment> parsed = new ArrayList<>();
        for(PunishmentConfig punishment: punishments)
            parsed.add(new Punishment(punishment.strikes(), actionOf(punishment.action()), punishment.minutes()));
        config.replacePunishments(guild, parsed);
    }
    
    public void writeIgnores(Guild guild, IgnoreConfig ignores)
    {
        List<Role> roles = new ArrayList<>();
        for(String roleId: ignores.roleIds() == null ? List.<String>of() : ignores.roleIds())
            roles.add(requireFound(guild.getRoleById(roleId)));
        List<GuildChannel> channels = new ArrayList<>();
        for(String channelId: ignores.channelIds() == null ? List.<String>of() : ignores.channelIds())
            channels.add(requireFound(guild.getGuildChannelById(channelId)));
        config.replaceIgnores(guild, roles, channels);
    }
    
    public void writeInviteWhitelist(Guild guild, List<String> guildIds)
    {
        List<Long> parsed = new ArrayList<>();
        for(String guildId: guildIds)
        {
            try
            {
                parsed.add(Long.parseUnsignedLong(guildId.trim()));
            }
            catch(NumberFormatException notAnId)
            {
                throw new InvalidSettingException("invalidServerId", guildId);
            }
        }
        config.replaceInviteWhitelist(guild, parsed);
    }
    
    private static GuildSummary summarize(Guild guild)
    {
        return new GuildSummary(guild.getId(), guild.getName(), guild.getIconUrl(), guild.getMemberCount());
    }
    
    private static Role roleOrNull(Guild guild, String roleId)
    {
        if(roleId == null || roleId.isEmpty())
            return null;
        return requireFound(guild.getRoleById(roleId));
    }
    
    private static <T> T requireFound(T entity)
    {
        if(entity == null)
            throw new InvalidSettingException("entityMissing");
        return entity;
    }
    
    private static Action actionOf(String name)
    {
        try
        {
            return Action.valueOf(name);
        }
        catch(IllegalArgumentException | NullPointerException unknown)
        {
            throw new InvalidSettingException("invalidAction", name);
        }
    }
}
