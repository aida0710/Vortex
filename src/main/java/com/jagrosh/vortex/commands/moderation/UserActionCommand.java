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
package com.jagrosh.vortex.commands.moderation;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.CommandAccess;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.commands.SlashCommand;
import com.jagrosh.vortex.moderation.ModerationService;
import com.jagrosh.vortex.moderation.ModerationService.Result;
import com.jagrosh.vortex.moderation.UserIdList;
import com.jagrosh.vortex.utils.FormatUtil;
import com.jagrosh.vortex.utils.OtherUtil;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.InteractionContextType;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * 複数のユーザーに同じ処罰（BAN、キック、ミュートなど）を行うコマンド。
 * 処罰の種類ごとに違うのは、名前・必要な権限・期間を取るか・実際の処理だけなので、1つのクラスで受ける。
 */
public class UserActionCommand implements SlashCommand
{
    private final static String USERS_OPTION = "users";
    private final static String DURATION_OPTION = "duration";
    private final static String REASON_OPTION = "reason";
    // 一度に処罰できる人数。応答の文字数（2000字）に収まり、レート制限にもかからない程度
    private final static int MAX_TARGETS = 20;
    
    /**
     * 1人に対する処罰の実行。
     */
    @FunctionalInterface
    public interface Action
    {
        /**
         * @param minutes 期間（分）。期間を取らない処罰、または期間の指定が無いときは0
         */
        CompletableFuture<Result> apply(Member moderator, long userId, int minutes, String reason);
    }
    
    private final Vortex vortex;
    private final String name;
    private final String description;
    // 「Successfully banned …」の banned にあたる語
    private final String pastTense;
    private final Permission requiredPermission;
    private final boolean takesDuration;
    private final Action action;
    
    public UserActionCommand(Vortex vortex, String name, String description, String pastTense, Permission requiredPermission, boolean takesDuration, Action action)
    {
        this.vortex = vortex;
        this.name = name;
        this.description = description;
        this.pastTense = pastTense;
        this.requiredPermission = requiredPermission;
        this.takesDuration = takesDuration;
        this.action = action;
    }
    
    /**
     * @return 処罰のコマンド一式
     */
    public static List<SlashCommand> all(Vortex vortex)
    {
        ModerationService service = vortex.getModerationService();
        return List.of(
            new UserActionCommand(vortex, "ban", "Bans users, optionally for a limited time", "banned", Permission.BAN_MEMBERS, true, 
                    (moderator, userId, minutes, reason) -> service.ban(moderator, userId, minutes, ModerationService.BAN_DELETE_DAYS, reason)),
            new UserActionCommand(vortex, "silentban", "Bans users without deleting their recent messages", "banned", Permission.BAN_MEMBERS, true, 
                    (moderator, userId, minutes, reason) -> service.ban(moderator, userId, minutes, 0, reason)),
            new UserActionCommand(vortex, "softban", "Bans and immediately unbans users to delete their recent messages", "softbanned", Permission.BAN_MEMBERS, false, 
                    (moderator, userId, minutes, reason) -> service.softban(moderator, userId, reason)),
            new UserActionCommand(vortex, "unban", "Unbans users", "unbanned", Permission.BAN_MEMBERS, false, 
                    (moderator, userId, minutes, reason) -> service.unban(moderator, userId, reason)),
            new UserActionCommand(vortex, "kick", "Kicks users", "kicked", Permission.KICK_MEMBERS, false, 
                    (moderator, userId, minutes, reason) -> service.kick(moderator, userId, reason)),
            new UserActionCommand(vortex, "mute", "Mutes users, optionally for a limited time", "muted", Permission.MODERATE_MEMBERS, true, 
                    service::mute),
            new UserActionCommand(vortex, "unmute", "Unmutes users", "unmuted", Permission.MODERATE_MEMBERS, false, 
                    (moderator, userId, minutes, reason) -> service.unmute(moderator, userId, reason))
        );
    }

    @Override
    public SlashCommandData data()
    {
        SlashCommandData data = Commands.slash(name, description)
                .setContexts(InteractionContextType.GUILD)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(requiredPermission))
                .addOption(OptionType.STRING, USERS_OPTION, "Users to act on (@mentions or IDs, separated by spaces)", true);
        if(takesDuration)
            data.addOption(OptionType.STRING, DURATION_OPTION, "How long, such as 30m, 12h or 7d (permanent if omitted)", false);
        return data.addOption(OptionType.STRING, REASON_OPTION, "Reason, recorded in the audit log and the mod log", false);
    }

    @Override
    public boolean isAllowed(SlashCommandInteractionEvent event)
    {
        return CommandAccess.isModerator(vortex, event.getMember(), event.getGuildChannel(), requiredPermission);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Permission botPermission = botPermission(event);
        if(!event.getGuild().getSelfMember().hasPermission(botPermission))
        {
            event.reply(Replies.error("I need the " + botPermission.getName() + " permission to do that.")).setEphemeral(true).queue();
            return;
        }
        Set<Long> userIds = UserIdList.parse(event.getOption(USERS_OPTION, OptionMapping::getAsString));
        if(userIds.isEmpty())
        {
            event.reply(Replies.error("Please include at least one user (@mention or ID)!")).setEphemeral(true).queue();
            return;
        }
        if(userIds.size() > MAX_TARGETS)
        {
            event.reply(Replies.error("Please include at most " + MAX_TARGETS + " users at once.")).setEphemeral(true).queue();
            return;
        }
        int minutes = 0;
        String durationText = event.getOption(DURATION_OPTION, OptionMapping::getAsString);
        if(durationText != null)
        {
            minutes = minutesOf(durationText);
            if(minutes <= 0)
            {
                event.reply(Replies.error("`" + durationText + "` is not a valid duration. Use a form such as `30m`, `12h` or `7d`.")).setEphemeral(true).queue();
                return;
            }
        }
        String reason = event.getOption(REASON_OPTION, "", OptionMapping::getAsString);
        int finalMinutes = minutes;
        
        // 人数が多いと3秒以内に終わらないので、先に応答を保留する
        event.deferReply().queue();
        List<CompletableFuture<Result>> pending = userIds.stream()
                .map(userId -> action.apply(event.getMember(), userId, finalMinutes, reason))
                .collect(Collectors.toList());
        CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new)).thenRun(() -> 
        {
            String duration = finalMinutes == 0 ? "" : " for " + FormatUtil.secondsToTimeCompact(finalMinutes * 60L);
            String report = pending.stream().map(CompletableFuture::join)
                    .map(result -> describe(result, duration))
                    .collect(Collectors.joining("\n"));
            event.getHook().sendMessage(report).queue();
        });
    }
    
    /**
     * ミュートに必要なBotの権限は、ミュートロールを使うかタイムアウトを使うかで変わる。
     */
    private Permission botPermission(SlashCommandInteractionEvent event)
    {
        boolean isMute = name.equals("mute") || name.equals("unmute");
        return isMute ? vortex.getModerationService().mutePermissionFor(event.getGuild()) : requiredPermission;
    }
    
    /**
     * @return 分に直した期間。読み取れなければ0以下
     */
    private static int minutesOf(String durationText)
    {
        int seconds = OtherUtil.parseTime(durationText);
        if(seconds <= 0)
            return seconds;
        return Math.max(1, (int)Math.round(seconds / 60.0));
    }
    
    private String describe(Result result, String duration)
    {
        String user = "<@" + result.userId() + ">";
        return switch(result.status())
        {
            case DONE -> Replies.success("Successfully " + pastTense + " " + user + duration);
            case FAILED -> Replies.error("Failed to " + name + " " + user);
            case MODERATOR_CANNOT_INTERACT -> Replies.error("You do not have permission to " + name + " " + user);
            case BOT_CANNOT_INTERACT -> Replies.error("I am unable to " + name + " " + user);
            case TARGET_IS_MODERATOR -> Replies.error("I won't " + name + " " + user + " because they have the Moderator Role");
            case NOT_IN_GUILD -> Replies.warning("The user " + user + " is not in this server.");
            case ALREADY_MUTED -> Replies.error(user + " is already muted!");
            case NOT_MUTED -> Replies.error(user + " is not muted!");
        };
    }
}
