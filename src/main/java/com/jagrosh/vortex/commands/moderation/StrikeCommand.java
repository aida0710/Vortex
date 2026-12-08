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
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.database.managers.PunishmentManager;
import com.jagrosh.vortex.moderation.ModerationService.Status;
import com.jagrosh.vortex.moderation.UserIdList;
import com.jagrosh.vortex.utils.FormatUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * ストライクを与える（/strike）・取り消す（/pardon）コマンド。
 */
public class StrikeCommand extends ModeratorCommand
{
    private final static String USERS_OPTION = "users";
    private final static String REASON_OPTION = "reason";
    private final static String COUNT_OPTION = "count";
    // 一度に対象にできる人数。IDからユーザーを取得する回数を抑える
    private final static int MAX_TARGETS = 20;
    
    private final boolean pardon;
    
    /**
     * @param pardon trueならストライクを取り消すコマンド、falseなら与えるコマンド
     */
    public StrikeCommand(Vortex vortex, boolean pardon)
    {
        super(vortex, Permission.BAN_MEMBERS);
        this.pardon = pardon;
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand(pardon ? "pardon" : "strike", pardon ? "Removes strikes from users" : "Applies strikes to users")
                .addOption(OptionType.STRING, USERS_OPTION, "Users (@mentions or IDs, separated by spaces)", true)
                .addOption(OptionType.STRING, REASON_OPTION, "Reason", true)
                .addOptions(new OptionData(OptionType.INTEGER, COUNT_OPTION, "Number of strikes (default 1)", false)
                        .setRequiredRange(1, PunishmentManager.MAX_STRIKES));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Set<Long> userIds = UserIdList.parse(event.getOption(USERS_OPTION, OptionMapping::getAsString));
        if(userIds.isEmpty() || userIds.size() > MAX_TARGETS)
        {
            event.reply(Replies.error("Please include between 1 and " + MAX_TARGETS + " users (@mentions or IDs)!")).setEphemeral(true).queue();
            return;
        }
        String reason = event.getOption(REASON_OPTION, OptionMapping::getAsString);
        int count = event.getOption(COUNT_OPTION, 1, OptionMapping::getAsInt);
        
        // サーバーにいない相手はIDからユーザーを取得するので、先に応答を保留して別スレッドで進める
        event.deferReply().queue();
        vortex.getThreadpool().execute(() -> 
        {
            List<String> report = new ArrayList<>();
            for(long userId: userIds)
                report.add(pardon ? pardon(event, userId, count, reason) : strike(event, userId, count, reason));
            event.getHook().sendMessage(String.join("\n", report)).queue();
        });
    }
    
    private String strike(SlashCommandInteractionEvent event, long userId, int count, String reason)
    {
        User target = retrieveUser(event, userId);
        if(target == null)
            return Replies.error("`" + userId + "` is not a valid user ID.");
        String refusal = refusalMessage(event, target);
        if(refusal != null)
            return refusal;
        vortex.getStrikeHandler().applyStrikes(event.getMember(), event.getTimeCreated(), target, count, reason);
        return Replies.success("Successfully gave `" + count + "` strikes to " + FormatUtil.formatUser(target));
    }
    
    private String pardon(SlashCommandInteractionEvent event, long userId, int count, String reason)
    {
        User target = retrieveUser(event, userId);
        if(target == null)
            return Replies.error("`" + userId + "` is not a valid user ID.");
        String refusal = refusalMessage(event, target);
        if(refusal != null)
            return refusal;
        int strikes = vortex.getDatabase().strikes.getStrikes(event.getGuild(), userId);
        if(strikes == 0)
            return Replies.warning(FormatUtil.formatUser(target) + " has no strikes.");
        int pardoned = Math.min(count, strikes);
        vortex.getStrikeHandler().pardonStrikes(event.getMember(), event.getTimeCreated(), userId, pardoned, reason);
        return Replies.success("Successfully pardoned `" + pardoned + "` strikes from " + FormatUtil.formatUser(target));
    }
    
    /**
     * @return 対象にできない理由の応答文。対象にしてよければnull
     */
    private String refusalMessage(SlashCommandInteractionEvent event, User target)
    {
        if(target.isBot())
            return Replies.error("Strikes cannot be given to or taken from bots (" + FormatUtil.formatFullUser(target) + ")");
        Status refusal = vortex.getModerationService().refusalFor(event.getMember(), event.getGuild().getMember(target));
        if(refusal == null)
            return null;
        // ストライクの取り消しは、相手がモデレーターでも構わない
        if(pardon && refusal == Status.TARGET_IS_MODERATOR)
            return null;
        return switch(refusal)
        {
            case MODERATOR_CANNOT_INTERACT -> Replies.error("You do not have permission to interact with " + FormatUtil.formatUser(target));
            case BOT_CANNOT_INTERACT -> Replies.error("I am unable to interact with " + FormatUtil.formatUser(target));
            default -> Replies.error("I won't strike " + FormatUtil.formatUser(target) + " because they have the Moderator Role");
        };
    }
    
    private User retrieveUser(SlashCommandInteractionEvent event, long userId)
    {
        try
        {
            return event.getJDA().retrieveUserById(userId).complete();
        }
        catch(RuntimeException unknownUser)
        {
            return null;
        }
    }
}
