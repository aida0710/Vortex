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
import com.jagrosh.vortex.database.managers.GuildSettingsDataManager;
import com.jagrosh.vortex.database.managers.GuildSettingsDataManager.GuildSettings;
import java.util.Arrays;
import net.dv8tion.jda.api.Permission;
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
    // Botがログを書くのに、出力先のチャンネルで必要な権限
    private final static Permission[] LOG_CHANNEL_PERMISSIONS = {Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, 
            Permission.MESSAGE_EMBED_LINKS, Permission.MESSAGE_ATTACH_FILES, Permission.MESSAGE_HISTORY};
    private final static String MISSING_PERMISSIONS = "I am missing the necessary permissions "
            + "(View Channel, Send Messages, Embed Links, Attach Files, and Read Message History) in %s!";
    
    /**
     * ログの種類。
     */
    private enum LogType
    {
        MOD("mod", "Moderation Logs"),
        MESSAGE("message", "Message Logs"),
        SERVER("server", "Server Logs"),
        VOICE("voice", "Voice Logs"),
        AVATAR("avatar", "Avatar Logs");
        
        private final String key, title;
        
        LogType(String key, String title)
        {
            this.key = key;
            this.title = title;
        }
        
        private static LogType of(String key)
        {
            return Arrays.stream(values()).filter(type -> type.key.equals(key)).findFirst().orElseThrow();
        }
        
        private TextChannel currentChannel(GuildSettings settings, Guild guild)
        {
            return switch(this)
            {
                case MOD -> settings.getModLogChannel(guild);
                case MESSAGE -> settings.getMessageLogChannel(guild);
                case SERVER -> settings.getServerLogChannel(guild);
                case VOICE -> settings.getVoiceLogChannel(guild);
                case AVATAR -> settings.getAvatarLogChannel(guild);
            };
        }
        
        private void setChannel(GuildSettingsDataManager settings, Guild guild, TextChannel channel)
        {
            switch(this)
            {
                case MOD -> settings.setModLogChannel(guild, channel);
                case MESSAGE -> settings.setMessageLogChannel(guild, channel);
                case SERVER -> settings.setServerLogChannel(guild, channel);
                case VOICE -> settings.setVoiceLogChannel(guild, channel);
                case AVATAR -> settings.setAvatarLogChannel(guild, channel);
            }
        }
    }
    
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
        LogType type = LogType.of(event.getOption(TYPE_OPTION, OptionMapping::getAsString));
        TextChannel channel = event.getOption(CHANNEL_OPTION, option -> option.getAsChannel().asTextChannel());
        boolean off = event.getOption(OFF_OPTION, false, OptionMapping::getAsBoolean);
        if(off)
        {
            type.setChannel(vortex.getDatabase().settings, guild, null);
            event.reply(Replies.success(type.title + " will not be sent")).queue();
            return;
        }
        if(channel == null)
        {
            event.reply(currentState(type, guild)).queue();
            return;
        }
        if(!guild.getSelfMember().hasPermission(channel, LOG_CHANNEL_PERMISSIONS))
        {
            event.reply(Replies.error(String.format(MISSING_PERMISSIONS, channel.getAsMention()))).queue();
            return;
        }
        if(type == LogType.MOD && !guild.getSelfMember().hasPermission(Permission.VIEW_AUDIT_LOGS))
        {
            event.reply(Replies.error("I need the View Audit Log permission to write Moderation Logs.")).queue();
            return;
        }
        type.setChannel(vortex.getDatabase().settings, guild, channel);
        if(type == LogType.MOD)
            vortex.getModLogger().setNeedUpdate(guild);
        event.reply(Replies.success(type.title + " will now be sent in " + channel.getAsMention())).queue();
    }
    
    private String currentState(LogType type, Guild guild)
    {
        TextChannel current = type.currentChannel(vortex.getDatabase().settings.getSettings(guild), guild);
        if(current == null)
            return Replies.warning(type.title + " are not currently enabled on the server. Please include a channel.");
        String state = Replies.success(type.title + " are currently being sent in " + current.getAsMention());
        if(!guild.getSelfMember().hasPermission(current, LOG_CHANNEL_PERMISSIONS))
            state += "\n" + Replies.warning(String.format(MISSING_PERMISSIONS, current.getAsMention()));
        return state;
    }
}
