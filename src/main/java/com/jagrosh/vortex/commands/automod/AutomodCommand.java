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

    @Override
    public SlashCommandData data()
    {
        return guildCommand("automod", "Configures the auto-moderator").addSubcommands(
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
    }
    
    private static OptionData strikes()
    {
        return new OptionData(OptionType.INTEGER, STRIKES_OPTION, "Number of strikes (0 to disable)", true).setRequiredRange(0, AutomodManager.MAX_STRIKES);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        AutomodConfig current = vortex.getGuildConfigService().automod(event.getGuild());
        try
        {
            event.reply(Replies.success(switch(event.getSubcommandName())
            {
                case "invites" -> setStrikes(event, current::withInviteStrikes, "posting invite links");
                case "referrals" -> setStrikes(event, current::withReferralStrikes, "posting referral or malicious links");
                case "copypastas" -> setStrikes(event, current::withCopypastaStrikes, "posting copypastas");
                case "everyone" -> setStrikes(event, current::withEveryoneStrikes, "attempting to ping @everyone/here");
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
            event.reply(Replies.error(invalid.getMessage())).queue();
        }
    }
    
    private void save(SlashCommandInteractionEvent event, AutomodConfig changed)
    {
        vortex.getGuildConfigService().setAutomod(event.getGuild(), changed);
    }
    
    private String setStrikes(SlashCommandInteractionEvent event, IntFunction<AutomodConfig> change, String offense)
    {
        int strikes = event.getOption(STRIKES_OPTION, OptionMapping::getAsInt);
        save(event, change.apply(strikes));
        return "Users will now receive `"+strikes+"` strikes for "+offense+".";
    }
    
    private String setMaxLines(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        int lines = event.getOption(LINES_OPTION, OptionMapping::getAsInt);
        save(event, current.withMaxLines(lines));
        return lines == 0 ? "There is now no maximum line limit." 
                : "Messages longer than `"+lines+"` lines will now be automatically deleted, "
                + "and users will receive strikes for every additional multiple of up to `"+lines+"` lines.";
    }
    
    private String setMaxMentions(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        Integer users = event.getOption(USERS_OPTION, OptionMapping::getAsInt);
        Integer roles = event.getOption(ROLES_OPTION, OptionMapping::getAsInt);
        if(users == null && roles == null)
            throw new InvalidSettingException("Please include a maximum for users, roles, or both.");
        int newUsers = users == null ? current.maxMentions() : users;
        int newRoles = roles == null ? current.maxRoleMentions() : roles;
        save(event, current.withMaxMentions(newUsers, newRoles));
        return "Maximum mentions per message: users " + (newUsers == 0 ? "`disabled`" : "**"+newUsers+"**") 
                + ", roles " + (newRoles == 0 ? "`disabled`" : "**"+newRoles+"**") 
                + ". Messages above a maximum are deleted, and the user receives 1 strike for every mention above it.";
    }
    
    private String setDuplicates(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        int strikeThreshold = event.getOption(STRIKE_THRESHOLD_OPTION, OptionMapping::getAsInt);
        if(strikeThreshold == 0)
        {
            save(event, current.withDuplicates(0, 0, 0));
            return "Anti-Duplicate has been disabled.";
        }
        // 削除は、ストライクが始まる2回前から始めるのが既定
        int defaultDeleteThreshold = Math.max(1, strikeThreshold - 2);
        int deleteThreshold = event.getOption(DELETE_THRESHOLD_OPTION, defaultDeleteThreshold, OptionMapping::getAsInt);
        int strikes = event.getOption(STRIKES_OPTION, 1, OptionMapping::getAsInt);
        save(event, current.withDuplicates(strikes, deleteThreshold, strikeThreshold));
        return "Anti-Duplicate will now delete duplicates starting at duplicate **"+deleteThreshold
                +"** and begin assigning **"+strikes+"** strikes for each duplicate starting at duplicate **"+strikeThreshold+"**.";
    }
    
    private String setDehoist(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        String character = event.getOption(CHARACTER_OPTION, "", OptionMapping::getAsString);
        save(event, current.withDehoistCharacter(character));
        return character.isEmpty() ? "No action will be taken on name hoisting." 
                : "Users will now be dehoisted if their displayed name starts with `"+character+"` or higher.";
    }
    
    private String setAutoRaid(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        int joins = event.getOption(JOINS_OPTION, OptionMapping::getAsInt);
        if(joins == 0)
        {
            save(event, current.withAutoRaid(0, 0));
            return "Auto-Anti-Raid mode has been disabled.";
        }
        Integer seconds = event.getOption(SECONDS_OPTION, OptionMapping::getAsInt);
        if(seconds == null)
            throw new InvalidSettingException("Please include the number of seconds.");
        save(event, current.withAutoRaid(joins, seconds));
        return "Anti-Raid mode will be enabled automatically when there are `"+joins+"` joins in `"+seconds+"` seconds.";
    }
    
    private String setResolveLinks(SlashCommandInteractionEvent event, AutomodConfig current)
    {
        boolean enabled = event.getOption(ENABLED_OPTION, OptionMapping::getAsBoolean);
        save(event, current.withResolveLinks(enabled));
        return "Link Resolving has been turned `"+(enabled ? "ON" : "OFF")+"`";
    }
}
