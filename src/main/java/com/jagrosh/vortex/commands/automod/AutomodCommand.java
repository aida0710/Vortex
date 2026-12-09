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
package com.jagrosh.vortex.commands.automod;

import com.jagrosh.vortex.database.managers.GuildToggleManager.GuildToggle;
import com.jagrosh.vortex.config.SpamRuleSetting;
import com.jagrosh.vortex.automod.SpamRule;
import java.util.Map;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.config.AutomodConfig;
import com.jagrosh.vortex.config.GuildConfigService;
import com.jagrosh.vortex.config.InvalidSettingException;
import com.jagrosh.vortex.database.managers.AutomodManager;
import com.jagrosh.vortex.utils.OtherUtil;
import java.util.function.IntFunction;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

/**
 * AutoModの各検査の設定。検査ごとにサブコマンドを1つ持つ。
 */
public class AutomodCommand extends AdminCommand
{
    private final static String STRIKES_OPTION = "strikes";
    private final static String LINES_OPTION = "lines";
    private final static String USERS_OPTION = "users";
    private final static String ROLES_OPTION = "roles";
    private final static String STRIKE_THRESHOLD_OPTION = "strike_threshold";
    private final static String DELETE_THRESHOLD_OPTION = "delete_threshold";
    private final static String CHARACTER_OPTION = "character";
    private final static String JOINS_OPTION = "joins";
    private final static String SECONDS_OPTION = "seconds";
    private final static String ENABLED_OPTION = "enabled";
    public AutomodCommand(Vortex vortex)
    {
        super(vortex);
    }

    private final static String LIMIT_OPTION = "limit";
    private final static String TOKENS_SUBCOMMAND = "tokens";
    // 追加の検査のサブコマンドの説明（英語。日本語訳は command_descriptions_ja.properties）
    private final static Map<SpamRule, String> SPAM_RULE_DESCRIPTIONS = Map.of(
            SpamRule.EMOJIS, "Sets strikes for messages with too many emojis",
            SpamRule.CAPS, "Sets strikes for messages written mostly in capital letters",
            SpamRule.ZALGO, "Sets strikes for messages with Zalgo text (stacked combining marks)",
            SpamRule.LINKS, "Sets strikes for messages that contain any link",
            SpamRule.ATTACHMENTS, "Sets strikes for sending too many attachments within 10 seconds",
            SpamRule.FLOOD, "Sets strikes for sending too many messages within 10 seconds");
    private final static Map<SpamRule, String> SPAM_RULE_LIMIT_DESCRIPTIONS = Map.of(
            SpamRule.EMOJIS, "Maximum emojis per message",
            SpamRule.CAPS, "Percentage of capital letters at which a message is deleted",
            SpamRule.ATTACHMENTS, "Maximum attachments within 10 seconds",
            SpamRule.FLOOD, "Maximum messages within 10 seconds");
    
    @Override
    public SlashCommandData data()
    {
        SlashCommandData command = guildCommand("automod", "Configures the auto-moderator").addSubcommands(
            new SubcommandData("invites", "Sets strikes for posting invite links to other servers").addOptions(strikes()),
            new SubcommandData("referrals", "Sets strikes for posting referral and malicious links").addOptions(strikes()),
            new SubcommandData("copypastas", "Sets strikes for posting known copypastas").addOptions(strikes()),
            new SubcommandData("everyone", "Sets strikes for attempting to ping @everyone or @here").addOptions(strikes()),
            new SubcommandData("maxlines", "Sets the maximum number of lines per message")
                    .addOptions(new OptionData(OptionType.INTEGER, LINES_OPTION, "Maximum lines (0 to disable)", true).setRequiredRange(0, GuildConfigService.MAX_LINES_LIMIT)),
            new SubcommandData("maxmentions", "Sets the maximum number of mentions per message")
                    .addOptions(new OptionData(OptionType.INTEGER, USERS_OPTION, "Maximum user mentions (0 to disable, otherwise at least "+AutomodManager.MENTION_MINIMUM+")", false)
                            .setRequiredRange(0, Short.MAX_VALUE))
                    .addOptions(new OptionData(OptionType.INTEGER, ROLES_OPTION, "Maximum role mentions (0 to disable, otherwise at least "+AutomodManager.ROLE_MENTION_MINIMUM+")", false)
                            .setRequiredRange(0, Short.MAX_VALUE)),
            new SubcommandData("duplicates", "Sets how repeated messages are deleted and punished")
                    .addOptions(new OptionData(OptionType.INTEGER, STRIKE_THRESHOLD_OPTION, "Number of duplicates at which strikes start (0 to disable)", true)
                            .setRequiredRange(0, GuildConfigService.MAX_DUPLICATE_THRESHOLD))
                    .addOptions(new OptionData(OptionType.INTEGER, DELETE_THRESHOLD_OPTION, "Number of duplicates at which messages start being deleted", false)
                            .setRequiredRange(1, GuildConfigService.MAX_DUPLICATE_THRESHOLD))
                    .addOptions(new OptionData(OptionType.INTEGER, STRIKES_OPTION, "Strikes for each duplicate after the strike threshold (default 1)", false)
                            .setRequiredRange(1, AutomodManager.MAX_STRIKES)),
            new SubcommandData("dehoist", "Sets the character at or below which names are dehoisted")
                    .addOption(OptionType.STRING, CHARACTER_OPTION, "One of "+OtherUtil.DEHOIST_JOINED.replace("`", "")+" (disables dehoisting if omitted)", false),
            new SubcommandData("autoraid", "Sets when Anti-Raid Mode turns on automatically")
                    .addOptions(new OptionData(OptionType.INTEGER, JOINS_OPTION, "Number of joins (0 to disable; 10 is recommended)", true).setRequiredRange(0, GuildConfigService.MAX_RAID_JOINS))
                    .addOptions(new OptionData(OptionType.INTEGER, SECONDS_OPTION, "Within how many seconds (10 is recommended)", false).setRequiredRange(2, GuildConfigService.MAX_RAID_SECONDS)),
            new SubcommandData("resolvelinks", "Sets whether links are followed to find invites and referral links behind redirects")
                    .addOption(OptionType.BOOLEAN, ENABLED_OPTION, "Whether to resolve links", true)
        );
        command.addSubcommands(new SubcommandData(TOKENS_SUBCOMMAND, "Sets whether messages containing a Discord token are deleted (no strikes)")
                .addOption(OptionType.BOOLEAN, ENABLED_OPTION, "Whether to delete messages that contain a Discord token", true));
        for(SpamRule rule: SpamRule.values())
        {
            SubcommandData subcommand = new SubcommandData(rule.key, SPAM_RULE_DESCRIPTIONS.get(rule)).addOptions(strikes());
            if(rule.hasLimit())
                subcommand.addOptions(new OptionData(OptionType.INTEGER, LIMIT_OPTION, SPAM_RULE_LIMIT_DESCRIPTIONS.get(rule) 
                        + " (default " + rule.defaultLimit + ")", false).setRequiredRange(rule.minLimit, rule.maxLimit));
            command.addSubcommands(subcommand);
        }
        return command;
    }
    
    private static OptionData strikes()
    {
        return new OptionData(OptionType.INTEGER, STRIKES_OPTION, "Number of strikes (0 to disable)", true).setRequiredRange(0, AutomodManager.MAX_STRIKES);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        AutomodConfig current = vortex.getGuildConfigService().automod(event.getGuild());
        SpamRule spamRule = SpamRule.ofKey(event.getSubcommandName());
        try
        {
            if(event.getSubcommandName().equals(TOKENS_SUBCOMMAND))
            {
                boolean enabled = event.getOption(ENABLED_OPTION, OptionMapping::getAsBoolean);
                vortex.getDatabase().toggles.setEnabled(event.getGuild(), GuildToggle.TOKEN_GUARD, enabled);
                event.reply(Replies.success(t.text(enabled ? "automod.tokensOn" : "automod.tokensOff"))).queue();
                return;
            }
            if(spamRule != null)
            {
                event.reply(Replies.success(setSpamRule(event, spamRule))).queue();
                return;
            }
            event.reply(Replies.success(switch(event.getSubcommandName())
            {
                case "invites" -> setStrikes(event, current::withInviteStrikes, "invites");
                case "referrals" -> setStrikes(event, current::withReferralStrikes, "referrals");
                case "copypastas" -> setStrikes(event, current::withCopypastaStrikes, "copypastas");
                case "everyone" -> setStrikes(event, current::withEveryoneStrikes, "everyone");
                case "maxlines" -> setMaxLines(event, current);
                case "maxmentions" -> setMaxMentions(event, current);
                case "duplicates" -> setDuplicates(event, current);
                case "dehoist" -> setDehoist(event, current);
                case "autoraid" -> setAutoRaid(event, current);
                default -> setResolveLinks(event, current);
            })).queue();
        }
        catch(InvalidSettingException invalid)
        {
            event.reply(Replies.error(invalid.describe(t))).queue();
        }
    }
    
    private String setSpamRule(SlashCommandInteractionEvent event, SpamRule rule)
    {
        Localizer t = text(event);
        GuildConfigService config = vortex.getGuildConfigService();
        int strikes = event.getOption(STRIKES_OPTION, OptionMapping::getAsInt);
        SpamRuleSetting current = config.spamRules(event.getGuild()).get(rule);
        int fallbackLimit = current.isEnabled() ? current.limit() : rule.defaultLimit;
        int limit = event.getOption(LIMIT_OPTION, fallbackLimit, OptionMapping::getAsInt);
        config.setSpamRule(event.getGuild(), rule, new SpamRuleSetting(limit, strikes));
        return strikes == 0 ? t.text("automod.spamRule.off", t.text("automod.spamRule.name." + rule.key))
                : t.text("automod.spamRule.set." + rule.key, strikes, limit);
    }
    
    private void save(SlashCommandInteractionEvent event, AutomodConfig changed)
    {
        vortex.getGuildConfigService().setAutomod(event.getGuild(), changed);
    }
    
    /**
     * @param check 検査の名前（文言のキー automod.offense.&lt;check&gt; に対応する）
     */
    private String setStrikes(SlashCommandInteractionEvent event, IntFunction<AutomodConfig> change, String check)
    {
        Localizer t = text(event);
        int strikes = event.getOption(STRIKES_OPTION, OptionMapping::getAsInt);
        save(event, change.apply(strikes));
        return t.text("automod.strikesSet", strikes, t.text("automod.offense." + check));
    }
    
    private String setMaxLines(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        int lines = event.getOption(LINES_OPTION, OptionMapping::getAsInt);
        save(event, current.withMaxLines(lines));
        return lines == 0 ? text(event).text("automod.maxLinesOff") : text(event).text("automod.maxLinesSet", lines);
    }
    
    private String setMaxMentions(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        Integer users = event.getOption(USERS_OPTION, OptionMapping::getAsInt);
        Integer roles = event.getOption(ROLES_OPTION, OptionMapping::getAsInt);
        if(users == null && roles == null)
            throw new InvalidSettingException("mentionLimitRequired");
        int newUsers = users == null ? current.maxMentions() : users;
        int newRoles = roles == null ? current.maxRoleMentions() : roles;
        save(event, current.withMaxMentions(newUsers, newRoles));
        Localizer t = text(event);
        return t.text("automod.maxMentionsSet", newUsers == 0 ? t.text("automod.disabledValue") : "**"+newUsers+"**", 
                newRoles == 0 ? t.text("automod.disabledValue") : "**"+newRoles+"**");
    }
    
    private String setDuplicates(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        int strikeThreshold = event.getOption(STRIKE_THRESHOLD_OPTION, OptionMapping::getAsInt);
        if(strikeThreshold == 0)
        {
            save(event, current.withDuplicates(0, 0, 0));
            return text(event).text("automod.duplicatesOff");
        }
        // 削除は、ストライクが始まる2回前から始めるのが既定
        int defaultDeleteThreshold = Math.max(1, strikeThreshold - 2);
        int deleteThreshold = event.getOption(DELETE_THRESHOLD_OPTION, defaultDeleteThreshold, OptionMapping::getAsInt);
        int strikes = event.getOption(STRIKES_OPTION, 1, OptionMapping::getAsInt);
        save(event, current.withDuplicates(strikes, deleteThreshold, strikeThreshold));
        return text(event).text("automod.duplicatesSet", deleteThreshold, strikes, strikeThreshold);
    }
    
    private String setDehoist(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        String character = event.getOption(CHARACTER_OPTION, "", OptionMapping::getAsString);
        save(event, current.withDehoistCharacter(character));
        return character.isEmpty() ? text(event).text("automod.dehoistOff") : text(event).text("automod.dehoistSet", character);
    }
    
    private String setAutoRaid(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        int joins = event.getOption(JOINS_OPTION, OptionMapping::getAsInt);
        if(joins == 0)
        {
            save(event, current.withAutoRaid(0, 0));
            return text(event).text("automod.autoRaidOff");
        }
        Integer seconds = event.getOption(SECONDS_OPTION, OptionMapping::getAsInt);
        if(seconds == null)
            throw new InvalidSettingException("raidSecondsRequired");
        save(event, current.withAutoRaid(joins, seconds));
        return text(event).text("automod.autoRaidSet", joins, seconds);
    }
    
    private String setResolveLinks(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        boolean enabled = event.getOption(ENABLED_OPTION, OptionMapping::getAsBoolean);
        save(event, current.withResolveLinks(enabled));
        return text(event).text("automod.resolveLinksSet", text(event).text(enabled ? "automod.on" : "automod.off"));
    }
}
