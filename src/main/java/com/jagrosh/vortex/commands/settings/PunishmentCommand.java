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
package com.jagrosh.vortex.commands.settings;

import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.config.GuildConfigService.Punishment;
import com.jagrosh.vortex.config.InvalidSettingException;
import com.jagrosh.vortex.database.managers.PunishmentManager;
import com.jagrosh.vortex.utils.FormatUtil;
import com.jagrosh.vortex.utils.OtherUtil;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * ストライクが何回たまったら、どの処罰をするかを設定する。
 */
public class PunishmentCommand extends AdminCommand
{
    private final static String STRIKES_OPTION = "strikes";
    private final static String ACTION_OPTION = "action";
    private final static String TIME_OPTION = "time";
    private final static String NONE = "none";
    private final static int SECONDS_PER_MINUTE = 60;
    
    public PunishmentCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("punishment", "Sets the action taken when a user reaches a number of strikes")
                .addOptions(new OptionData(OptionType.INTEGER, STRIKES_OPTION, "Number of strikes at which to perform the action", true)
                        .setRequiredRange(1, PunishmentManager.MAX_STRIKES))
                .addOptions(new OptionData(OptionType.STRING, ACTION_OPTION, "Action to perform", true)
                        .addChoice("None (remove the punishment)", NONE)
                        .addChoice("Mute", Action.MUTE.name())
                        .addChoice("Kick", Action.KICK.name())
                        .addChoice("Softban", Action.SOFTBAN.name())
                        .addChoice("Silentban", Action.SILENTBAN.name())
                        .addChoice("Ban", Action.BAN.name()))
                .addOption(OptionType.STRING, TIME_OPTION, "For Mute and Ban: how long, such as 30m or 7d (permanent if omitted)", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        Guild guild = event.getGuild();
        int strikes = event.getOption(STRIKES_OPTION, OptionMapping::getAsInt);
        String actionName = event.getOption(ACTION_OPTION, OptionMapping::getAsString);
        String timeText = event.getOption(TIME_OPTION, OptionMapping::getAsString);
        
        String message;
        try
        {
            if(actionName.equals(NONE))
            {
                vortex.getGuildConfigService().removePunishment(guild, strikes);
                message = t.text("punishment.removed", strikes);
            }
            else
            {
                Action action = Action.valueOf(actionName);
                int minutes = minutesOf(action, timeText);
                vortex.getGuildConfigService().setPunishment(guild, new Punishment(strikes, action, minutes));
                String punished = "`" + t.text("logverb." + action.name()) + "`";
                message = minutes > 0 
                        ? t.text("punishment.setTimed", punished, strikes, FormatUtil.secondsToTime(minutes*(long)SECONDS_PER_MINUTE, t))
                        : t.text("punishment.set", punished, strikes);
            }
        }
        catch(InvalidSettingException invalid)
        {
            event.reply(Replies.error(invalid.describe(t))).queue();
            return;
        }
        event.reply(Replies.success(message))
                .setEmbeds(new EmbedBuilder().setColor(guild.getSelfMember().getColor())
                        .addField(vortex.getDatabase().actions.getAllPunishmentsDisplay(guild, t))
                        .build())
                .queue();
    }
    
    /**
     * @return 期間（分）。期間を取らない処罰と、期間の指定が無いときは0
     */
    private static int minutesOf(Action action, String timeText)
    {
        boolean timed = action == Action.MUTE || action == Action.BAN;
        if(!timed || timeText == null)
            return 0;
        int seconds = OtherUtil.parseTime(timeText);
        if(seconds <= 0)
            throw new InvalidSettingException("invalidTime");
        return Math.max(1, seconds / SECONDS_PER_MINUTE);
    }
}
