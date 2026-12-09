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
package com.jagrosh.vortex.commands.settings;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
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
            type.addChoice(logType.title, logType.key);
        return guildCommand("log", "Views or sets the channel a log is sent to")
                .addOptions(type)
                .addOptions(new OptionData(OptionType.CHANNEL, CHANNEL_OPTION, "Channel to send the log to (shows the current channel if omitted)", false)
                        .setChannelTypes(ChannelType.TEXT))
                .addOption(OptionType.BOOLEAN, OFF_OPTION, "Stop sending this log", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Guild guild = event.getGuild();
        GuildConfigService config = vortex.getGuildConfigService();
        LogType type = LogType.of(event.getOption(TYPE_OPTION, OptionMapping::getAsString));
        TextChannel channel = event.getOption(CHANNEL_OPTION, option -> option.getAsChannel().asTextChannel());
        boolean off = event.getOption(OFF_OPTION, false, OptionMapping::getAsBoolean);
        if(!off && channel == null)
        {
            event.reply(currentState(type, guild)).queue();
            return;
        }
        try
        {
            config.setLogChannel(guild, type, off ? null : channel);
            event.reply(Replies.success(off ? type.title + " will not be sent" : type.title + " will now be sent in " + channel.getAsMention())).queue();
        }
        catch(InvalidSettingException invalid)
        {
            event.reply(Replies.error(invalid.getMessage())).queue();
        }
    }
    
    private String currentState(LogType type, Guild guild)
    {
        TextChannel current = vortex.getGuildConfigService().logChannel(guild, type);
        if(current == null)
            return Replies.warning(type.title + " are not currently enabled on the server. Please include a channel.");
        String state = Replies.success(type.title + " are currently being sent in " + current.getAsMention());
        if(!guild.getSelfMember().hasPermission(current, GuildConfigService.LOG_CHANNEL_PERMISSIONS))
            state += "\n" + Replies.warning("I am missing some of the permissions I need in " + current.getAsMention() + "!");
        return state;
    }
}
