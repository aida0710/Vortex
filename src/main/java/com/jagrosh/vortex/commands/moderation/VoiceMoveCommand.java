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
package com.jagrosh.vortex.commands.moderation;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import java.util.List;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.ChannelType;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * ボイスチャンネルにいる全員を、別のボイスチャンネルへ移す。
 */
public class VoiceMoveCommand extends ModeratorCommand
{
    private final static String FROM_OPTION = "from";
    private final static String TO_OPTION = "to";
    
    public VoiceMoveCommand(Vortex vortex)
    {
        super(vortex, Permission.VOICE_MOVE_OTHERS);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("voicemove", "Moves everyone in a voice channel to another voice channel")
                .addOptions(new OptionData(OptionType.CHANNEL, TO_OPTION, "Voice channel to move users to", true)
                        .setChannelTypes(ChannelType.VOICE, ChannelType.STAGE))
                .addOptions(new OptionData(OptionType.CHANNEL, FROM_OPTION, "Voice channel to move users from (your current voice channel if omitted)", false)
                        .setChannelTypes(ChannelType.VOICE, ChannelType.STAGE));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        if(!ensureBotPermissions(event, Permission.VOICE_MOVE_OTHERS))
            return;
        Localizer t = text(event);
        AudioChannel to = event.getOption(TO_OPTION, option -> option.getAsChannel().asAudioChannel());
        AudioChannel from = event.getOption(FROM_OPTION, option -> option.getAsChannel().asAudioChannel());
        if(from == null && event.getMember().getVoiceState() != null)
            from = event.getMember().getVoiceState().getChannel();
        if(from == null)
        {
            event.reply(Replies.error(t.text("voicemove.noSource"))).setEphemeral(true).queue();
            return;
        }
        if(from.getIdLong() == to.getIdLong())
        {
            event.reply(Replies.error(t.text("voicemove.sameChannel"))).setEphemeral(true).queue();
            return;
        }
        List<Member> members = from.getMembers();
        if(members.isEmpty())
        {
            event.reply(Replies.warning(t.text("voicemove.empty", from.getName()))).queue();
            return;
        }
        members.forEach(member -> event.getGuild().moveVoiceMember(member, to).queue(success -> {}, failure -> {}));
        event.reply(Replies.success(t.text("voicemove.moving", members.size(), from.getName(), to.getName()))).queue();
    }
}
