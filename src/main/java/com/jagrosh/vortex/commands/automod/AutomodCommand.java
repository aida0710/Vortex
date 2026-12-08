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
package com.jagrosh.vortex.commands.automod;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.database.managers.AutomodManager;
import com.jagrosh.vortex.utils.OtherUtil;
import net.dv8tion.jda.api.entities.Guild;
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
    // 自動レイドモードの発動条件に指定できる上限
    private final static int MAX_RAID_JOINS = 1000;
    private final static int MAX_RAID_SECONDS = 3600;
    // 重複の回数として指定できる上限
    private final static int MAX_DUPLICATE_THRESHOLD = 100;
    // 行数の上限として指定できる最大値。Discordのメッセージは最大4000文字
    private final static int MAX_LINES_LIMIT = 4000;
    
    public AutomodCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("automod", "Configures the auto-moderator").addSubcommands(
            new SubcommandData("invites", "Sets strikes for posting invite links to other servers").addOptions(strikes()),
            new SubcommandData("referrals", "Sets strikes for posting referral and malicious links").addOptions(strikes()),
            new SubcommandData("copypastas", "Sets strikes for posting known copypastas").addOptions(strikes()),
            new SubcommandData("everyone", "Sets strikes for attempting to ping @everyone or @here").addOptions(strikes()),
            new SubcommandData("maxlines", "Sets the maximum number of lines per message")
                    .addOptions(new OptionData(OptionType.INTEGER, LINES_OPTION, "Maximum lines (0 to disable)", true).setRequiredRange(0, MAX_LINES_LIMIT)),
            new SubcommandData("maxmentions", "Sets the maximum number of mentions per message")
                    .addOptions(new OptionData(OptionType.INTEGER, USERS_OPTION, "Maximum user mentions (0 to disable, otherwise at least "+AutomodManager.MENTION_MINIMUM+")", false)
                            .setRequiredRange(0, Short.MAX_VALUE))
                    .addOptions(new OptionData(OptionType.INTEGER, ROLES_OPTION, "Maximum role mentions (0 to disable, otherwise at least "+AutomodManager.ROLE_MENTION_MINIMUM+")", false)
                            .setRequiredRange(0, Short.MAX_VALUE)),
            new SubcommandData("duplicates", "Sets how repeated messages are deleted and punished")
                    .addOptions(new OptionData(OptionType.INTEGER, STRIKE_THRESHOLD_OPTION, "Number of duplicates at which strikes start (0 to disable)", true)
                            .setRequiredRange(0, MAX_DUPLICATE_THRESHOLD))
                    .addOptions(new OptionData(OptionType.INTEGER, DELETE_THRESHOLD_OPTION, "Number of duplicates at which messages start being deleted", false)
                            .setRequiredRange(1, MAX_DUPLICATE_THRESHOLD))
                    .addOptions(new OptionData(OptionType.INTEGER, STRIKES_OPTION, "Strikes for each duplicate after the strike threshold (default 1)", false)
                            .setRequiredRange(1, AutomodManager.MAX_STRIKES)),
            new SubcommandData("dehoist", "Sets the character at or below which names are dehoisted")
                    .addOption(OptionType.STRING, CHARACTER_OPTION, "One of "+OtherUtil.DEHOIST_JOINED.replace("`", "")+" (disables dehoisting if omitted)", false),
            new SubcommandData("autoraid", "Sets when Anti-Raid Mode turns on automatically")
                    .addOptions(new OptionData(OptionType.INTEGER, JOINS_OPTION, "Number of joins (0 to disable; 10 is recommended)", true).setRequiredRange(0, MAX_RAID_JOINS))
                    .addOptions(new OptionData(OptionType.INTEGER, SECONDS_OPTION, "Within how many seconds (10 is recommended)", false).setRequiredRange(2, MAX_RAID_SECONDS)),
            new SubcommandData("resolvelinks", "Sets whether links are followed to find invites and referral links behind redirects")
                    .addOption(OptionType.BOOLEAN, ENABLED_OPTION, "Whether to resolve links", true)
        );
    }
    
    private static OptionData strikes()
    {
        return new OptionData(OptionType.INTEGER, STRIKES_OPTION, "Number of strikes (0 to disable)", true).setRequiredRange(0, AutomodManager.MAX_STRIKES);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        String message = switch(event.getSubcommandName())
        {
            case "invites" -> setStrikes(event, "Anti-Invite", "posting invite links", vortex.getDatabase().automod::setInviteStrikes);
            case "referrals" -> setStrikes(event, "Anti-Referral", "posting referral or malicious links", vortex.getDatabase().automod::setRefStrikes);
            case "copypastas" -> setStrikes(event, "Anti-Copypasta", "posting copypastas", vortex.getDatabase().automod::setCopypastaStrikes);
            case "everyone" -> setStrikes(event, "Anti-Everyone", "attempting to ping @everyone/here", vortex.getDatabase().automod::setEveryoneStrikes);
            case "maxlines" -> setMaxLines(event);
            case "maxmentions" -> setMaxMentions(event);
            case "duplicates" -> setDuplicates(event);
            case "dehoist" -> setDehoist(event);
            case "autoraid" -> setAutoRaid(event);
            case "resolvelinks" -> setResolveLinks(event);
            default -> Replies.error("Unknown setting.");
        };
        event.reply(message).queue();
    }
    
    /**
     * サーバーと値を受け取って保存する処理。
     */
    @FunctionalInterface
    private interface StrikeSetter
    {
        void set(Guild guild, int strikes);
    }
    
    private String setStrikes(SlashCommandInteractionEvent event, String featureName, String offense, StrikeSetter setter)
    {
        int strikes = event.getOption(STRIKES_OPTION, OptionMapping::getAsInt);
        if(strikes > 0 && lacksPunishments(event))
            return needsPunishment(featureName);
        setter.set(event.getGuild(), strikes);
        return Replies.success("Users will now receive `"+strikes+"` strikes for "+offense+".");
    }
    
    private String setMaxLines(SlashCommandInteractionEvent event)
    {
        int lines = event.getOption(LINES_OPTION, OptionMapping::getAsInt);
        if(lines > 0 && lacksPunishments(event))
            return needsPunishment("Max Lines");
        vortex.getDatabase().automod.setMaxLines(event.getGuild(), lines);
        return Replies.success(lines == 0 ? "There is now no maximum line limit." 
                : "Messages longer than `"+lines+"` lines will now be automatically deleted, "
                + "and users will receive strikes for every additional multiple of up to `"+lines+"` lines.");
    }
    
    private String setMaxMentions(SlashCommandInteractionEvent event)
    {
        Integer users = event.getOption(USERS_OPTION, OptionMapping::getAsInt);
        Integer roles = event.getOption(ROLES_OPTION, OptionMapping::getAsInt);
        if(users == null && roles == null)
            return Replies.error("Please include a maximum for users, roles, or both.");
        if(users != null && users != 0 && users < AutomodManager.MENTION_MINIMUM)
            return Replies.error("Maximum mentions must be at least `"+AutomodManager.MENTION_MINIMUM+"`");
        if(roles != null && roles != 0 && roles < AutomodManager.ROLE_MENTION_MINIMUM)
            return Replies.error("Maximum role mentions must be at least `"+AutomodManager.ROLE_MENTION_MINIMUM+"`");
        boolean enabling = (users != null && users > 0) || (roles != null && roles > 0);
        if(enabling && lacksPunishments(event))
            return needsPunishment("Max Mentions");
        StringBuilder message = new StringBuilder();
        if(users != null)
        {
            vortex.getDatabase().automod.setMaxMentions(event.getGuild(), users);
            message.append(users == 0 ? "Anti-Mention for user mentions has been disabled." 
                    : "Set the maximum allowed mentions to **"+users+"** users. Messages containing more than **"+users
                    +"** mentions will be deleted and the user will obtain 1 strike for every mention above the maximum.");
        }
        if(roles != null)
        {
            vortex.getDatabase().automod.setMaxRoleMentions(event.getGuild(), roles);
            message.append(message.length() == 0 ? "" : "\n").append(roles == 0 ? "Anti-Mention for Role mentions has been disabled." 
                    : "Set the maximum allowed role mentions to **"+roles+"** roles.");
        }
        return Replies.success(message.toString());
    }
    
    private String setDuplicates(SlashCommandInteractionEvent event)
    {
        int strikeThreshold = event.getOption(STRIKE_THRESHOLD_OPTION, OptionMapping::getAsInt);
        if(strikeThreshold == 0)
        {
            vortex.getDatabase().automod.setDupeSettings(event.getGuild(), 0, 0, 0);
            return Replies.success("Anti-Duplicate has been disabled.");
        }
        // 削除は、ストライクが始まる2回前から始めるのが既定
        int defaultDeleteThreshold = Math.max(1, strikeThreshold - 2);
        int deleteThreshold = event.getOption(DELETE_THRESHOLD_OPTION, defaultDeleteThreshold, OptionMapping::getAsInt);
        int strikes = event.getOption(STRIKES_OPTION, 1, OptionMapping::getAsInt);
        if(lacksPunishments(event))
            return needsPunishment("Anti-Duplicate");
        vortex.getDatabase().automod.setDupeSettings(event.getGuild(), strikes, deleteThreshold, strikeThreshold);
        return Replies.success("Anti-Duplicate will now delete duplicates starting at duplicate **"+deleteThreshold
                +"** and begin assigning **"+strikes+"** strikes for each duplicate starting at duplicate **"+strikeThreshold+"**.");
    }
    
    private String setDehoist(SlashCommandInteractionEvent event)
    {
        String character = event.getOption(CHARACTER_OPTION, OptionMapping::getAsString);
        if(character == null)
        {
            vortex.getDatabase().automod.setDehoistChar(event.getGuild(), (char)0);
            return Replies.success("No action will be taken on name hoisting.");
        }
        if(character.length() != 1 || new String(OtherUtil.DEHOIST_ORIGINAL).indexOf(character.charAt(0)) == -1)
            return Replies.error("Provided symbol must be one character of the following: "+OtherUtil.DEHOIST_JOINED);
        vortex.getDatabase().automod.setDehoistChar(event.getGuild(), character.charAt(0));
        return Replies.success("Users will now be dehoisted if their displayed name starts with `"+character+"` or higher.");
    }
    
    private String setAutoRaid(SlashCommandInteractionEvent event)
    {
        int joins = event.getOption(JOINS_OPTION, OptionMapping::getAsInt);
        if(joins == 0)
        {
            vortex.getDatabase().automod.setAutoRaidMode(event.getGuild(), 0, 0);
            return Replies.success("Auto-Anti-Raid mode has been disabled.");
        }
        if(joins < 2)
            return Replies.error("The number of joins must be at least 2.");
        Integer seconds = event.getOption(SECONDS_OPTION, OptionMapping::getAsInt);
        if(seconds == null)
            return Replies.error("Please include the number of seconds.");
        vortex.getDatabase().automod.setAutoRaidMode(event.getGuild(), joins, seconds);
        return Replies.success("Anti-Raid mode will be enabled automatically when there are `"+joins+"` joins in `"+seconds+"` seconds.");
    }
    
    private String setResolveLinks(SlashCommandInteractionEvent event)
    {
        boolean enabled = event.getOption(ENABLED_OPTION, OptionMapping::getAsBoolean);
        if(enabled && !vortex.getAutoMod().canResolveLinks())
            return Replies.error("Link resolving is not set up on this bot (`url-resolver` in the configuration).");
        vortex.getDatabase().automod.setResolveUrls(event.getGuild(), enabled);
        return Replies.success("Link Resolving has been turned `"+(enabled ? "ON" : "OFF")+"`");
    }
    
    /**
     * ストライクを与える検査は、処罰が1つも設定されていないと何も起きないので、有効にさせない。
     */
    private boolean lacksPunishments(SlashCommandInteractionEvent event)
    {
        return !vortex.getDatabase().actions.hasPunishments(event.getGuild());
    }
    
    private static String needsPunishment(String featureName)
    {
        return Replies.error(featureName+" cannot be enabled without first setting at least one punishment (`/punishment`).");
    }
}
