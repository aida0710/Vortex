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

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.config.GuildConfigService;
import com.jagrosh.vortex.config.GuildConfigService.LogType;
import com.jagrosh.vortex.config.InvalidSettingException;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.ChannelType;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * ログの出力先のチャンネルを、ログの種類ごとに表示・設定する。
 */
public class LogChannelCommand extends AdminCommand
{
    private final static String TYPE_OPTION = "type";
    private final static String CHANNEL_OPTION = "channel";
    private final static String OFF_OPTION = "off";
    public LogChannelCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        OptionData type = new OptionData(OptionType.STRING, TYPE_OPTION, "Which log to view or change", true);
        for(LogType logType: LogType.values())
            type.addChoice(logType.englishName, logType.key);
        return guildCommand("log", "Views or sets the channel a log is sent to")
                .addOptions(type)
                .addOptions(new OptionData(OptionType.CHANNEL, CHANNEL_OPTION, "Channel to send the log to (shows the current channel if omitted)", false)
                        .setChannelTypes(ChannelType.TEXT))
                .addOption(OptionType.BOOLEAN, OFF_OPTION, "Stop sending this log", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        Guild guild = event.getGuild();
        GuildConfigService config = vortex.getGuildConfigService();
        LogType type = LogType.of(event.getOption(TYPE_OPTION, OptionMapping::getAsString));
        TextChannel channel = event.getOption(CHANNEL_OPTION, option -> option.getAsChannel().asTextChannel());
        boolean off = event.getOption(OFF_OPTION, false, OptionMapping::getAsBoolean);
        if(!off && channel == null)
        {
            event.reply(currentState(t, type, guild)).queue();
            return;
        }
        try
        {
            config.setLogChannel(guild, type, off ? null : channel);
            String logName = t.text("log." + type.key + ".name");
            event.reply(Replies.success(off ? t.text("logchannel.off", logName) : t.text("logchannel.set", logName, channel.getAsMention()))).queue();
        }
        catch(InvalidSettingException invalid)
        {
            event.reply(Replies.error(invalid.describe(t))).queue();
        }
    }
    
    private String currentState(Localizer t, LogType type, Guild guild)
    {
        String logName = t.text("log." + type.key + ".name");
        TextChannel current = vortex.getGuildConfigService().logChannel(guild, type);
        if(current == null)
            return Replies.warning(t.text("logchannel.notEnabled", logName));
        String state = Replies.success(t.text("logchannel.current", logName, current.getAsMention()));
        if(!guild.getSelfMember().hasPermission(current, GuildConfigService.LOG_CHANNEL_PERMISSIONS))
            state += "\n" + Replies.warning(t.text("logchannel.missingPermissions", current.getAsMention()));
        return state;
    }
}
