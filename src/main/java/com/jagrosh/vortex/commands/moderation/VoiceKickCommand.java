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
import com.jagrosh.vortex.moderation.ModerationService.Status;
import com.jagrosh.vortex.moderation.UserIdList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * ユーザーをボイスチャンネルから切断する。
 */
public class VoiceKickCommand extends ModeratorCommand
{
    private final static String USERS_OPTION = "users";
    // 一度に対象にできる人数。応答の文字数（2000字）に収める
    private final static int MAX_TARGETS = 20;
    
    public VoiceKickCommand(Vortex vortex)
    {
        super(vortex, Permission.VOICE_MOVE_OTHERS);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("voicekick", "Disconnects users from voice channels")
                .addOption(OptionType.STRING, USERS_OPTION, "Users to disconnect (@mentions or IDs, separated by spaces)", true);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        if(!ensureBotPermissions(event, Permission.VOICE_MOVE_OTHERS))
            return;
        Set<Long> userIds = UserIdList.parse(event.getOption(USERS_OPTION, OptionMapping::getAsString));
        if(userIds.isEmpty() || userIds.size() > MAX_TARGETS)
        {
            event.reply(Replies.error(text(event).text("command.usersRange", MAX_TARGETS))).setEphemeral(true).queue();
            return;
        }
        event.deferReply().queue();
        List<CompletableFuture<String>> pending = userIds.stream().map(userId -> disconnect(event, userId)).collect(Collectors.toList());
        CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new)).thenRun(() -> 
                event.getHook().sendMessage(pending.stream().map(CompletableFuture::join).collect(Collectors.joining("\n"))).queue());
    }
    
    private CompletableFuture<String> disconnect(SlashCommandInteractionEvent event, long userId)
    {
        Localizer t = text(event);
        String verb = t.text("action.voicekick.verb");
        String user = "<@" + userId + ">";
        Member target = event.getGuild().getMemberById(userId);
        if(target == null)
            return CompletableFuture.completedFuture(Replies.warning(t.text("moderation.notInGuild", user)));
        Status refusal = vortex.getModerationService().refusalFor(event.getMember(), target);
        if(refusal != null)
            return CompletableFuture.completedFuture(switch(refusal)
            {
                case MODERATOR_CANNOT_INTERACT -> Replies.error(t.text("moderation.youCannot", verb, user));
                case BOT_CANNOT_INTERACT -> Replies.error(t.text("moderation.botCannot", verb, user));
                default -> Replies.error(t.text("moderation.targetIsModerator", verb, user));
            });
        if(target.getVoiceState() == null || !target.getVoiceState().inAudioChannel())
            return CompletableFuture.completedFuture(Replies.warning(t.text("moderation.notInVoice", user)));
        return event.getGuild().kickVoiceMember(target).submit().handle((success, failure) -> failure == null 
                ? Replies.success(t.text("moderation.done", t.text("action.voicekick.past"), user, "")) 
                : Replies.error(t.text("moderation.failed", verb, user)));
    }
}
