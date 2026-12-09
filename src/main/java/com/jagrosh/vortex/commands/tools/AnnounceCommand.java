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
package com.jagrosh.vortex.commands.tools;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.utils.FormatUtil;
import java.util.EnumSet;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * ロールにメンションを付けたお知らせを、指定のチャンネルへ送る。
 */
public class AnnounceCommand extends ModeratorCommand
{
    private final static String CHANNEL_OPTION = "channel";
    private final static String ROLE_OPTION = "role";
    private final static String MESSAGE_OPTION = "message";
    
    public AnnounceCommand(Vortex vortex)
    {
        super(vortex, Permission.MESSAGE_MENTION_EVERYONE);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("announce", "Sends a message that pings a role to a channel")
                .addOption(OptionType.CHANNEL, CHANNEL_OPTION, "Channel to send the announcement to", true)
                .addOption(OptionType.ROLE, ROLE_OPTION, "Role to ping", true)
                .addOptions(new OptionData(OptionType.STRING, MESSAGE_OPTION, "Announcement text", true).setMaxLength(Message.MAX_CONTENT_LENGTH));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        if(!(event.getOption(CHANNEL_OPTION, OptionMapping::getAsChannel) instanceof GuildMessageChannel channel))
        {
            event.reply(Replies.error("Announcements can only be sent to channels that hold messages.")).setEphemeral(true).queue();
            return;
        }
        Role role = event.getOption(ROLE_OPTION, OptionMapping::getAsRole);
        if(!channel.canTalk())
        {
            event.reply(Replies.warning("I do not have permission to Send Messages in "+channel.getAsMention()+"!")).queue();
            return;
        }
        if(!channel.canTalk(event.getMember()))
        {
            event.reply(Replies.error("You do not have permission to Send Messages in "+channel.getAsMention()+"!")).queue();
            return;
        }
        if(!event.getMember().canInteract(role))
        {
            event.reply(Replies.error("You cannot ping the `"+role.getName()+"` role because it is not below your highest role.")).queue();
            return;
        }
        String message = role.getAsMention()+": " + FormatUtil.filterEveryone(event.getOption(MESSAGE_OPTION, OptionMapping::getAsString));
        if(message.length() > Message.MAX_CONTENT_LENGTH)
            message = message.substring(0, Message.MAX_CONTENT_LENGTH);
        // 送るメンションをこのロールだけに限る。Botが「全員にメンション」の権限を持っていれば、メンション不可のロールにも通知される
        channel.sendMessage(message).setAllowedMentions(EnumSet.of(Message.MentionType.ROLE)).mentionRoles(role.getIdLong()).queue(
                sent -> event.reply(Replies.success("Announcement for `"+role.getName()+"` sent to "+channel.getAsMention()+"!")).queue(),
                failure -> event.reply(Replies.error("Failed to send message.")).queue());
    }
}
