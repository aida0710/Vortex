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

import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.utils.FormatUtil;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Guild.Ban;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * ユーザーのストライク数と、ミュート・BANの状態を表示する。
 */
public class CheckCommand extends ModeratorCommand
{
    private final static String USER_OPTION = "user";
    private final static int SECONDS_PER_MINUTE = 60;
    
    public CheckCommand(Vortex vortex)
    {
        super(vortex, Permission.BAN_MEMBERS);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("check", "Shows a user's strikes and mute/ban status")
                .addOption(OptionType.USER, USER_OPTION, "User to check (members, or any user by ID)", true);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        if(!ensureBotPermissions(event, Permission.BAN_MEMBERS))
            return;
        User user = event.getOption(USER_OPTION, OptionMapping::getAsUser);
        event.deferReply().queue();
        if(event.getGuild().isMember(user))
            sendStatus(event, user, null);
        else
            event.getGuild().retrieveBan(user).queue(ban -> sendStatus(event, user, ban), notBanned -> sendStatus(event, user, null));
    }
    
    private void sendStatus(SlashCommandInteractionEvent event, User user, Ban ban)
    {
        Localizer t = text(event);
        Guild guild = event.getGuild();
        int strikes = vortex.getDatabase().strikes.getStrikes(guild, user.getIdLong());
        int secondsMuted = vortex.getDatabase().tempmutes.secondsUntilUnmute(guild, user.getIdLong());
        int secondsBanned = vortex.getDatabase().tempbans.secondsUntilUnban(guild, user.getIdLong());
        String status = t.text("check.title", FormatUtil.formatFullUser(user))+"\n"
                + Action.STRIKE.getEmoji() + " " + t.text("check.strikes", strikes) + "\n"
                + Action.MUTE.getEmoji() + " " + t.text("check.muted", muteStatus(t, guild.getMember(user))) + "\n"
                + Action.TEMPMUTE.getEmoji() + " " + t.text("check.muteRemaining", remaining(t, secondsMuted)) + "\n"
                + Action.BAN.getEmoji() + " " + (ban==null ? t.text("check.banned", t.text("check.no")) 
                        : t.text("check.bannedWithReason", t.text("check.yes"), ban.getReason())) + "\n"
                + Action.TEMPBAN.getEmoji() + " " + t.text("check.banRemaining", remaining(t, secondsBanned));
        event.getHook().sendMessage(Replies.success(status)).queue();
    }
    
    private String muteStatus(Localizer t, Member member)
    {
        if(member == null)
            return t.text("check.notInServer");
        Role mutedRole = vortex.getModerationService().mutedRoleOf(member.getGuild());
        boolean hasMutedRole = mutedRole != null && member.getRoles().contains(mutedRole);
        return t.text(hasMutedRole || member.isTimedOut() ? "check.yes" : "check.no");
    }
    
    /**
     * @param seconds 解除までの秒数。無期限なら Integer.MAX_VALUE、期限つきの記録が無ければ0
     */
    private static String remaining(Localizer t, int seconds)
    {
        if(seconds == 0)
            return t.text("check.none");
        if(seconds == Integer.MAX_VALUE)
            return t.text("check.permanent");
        return seconds < SECONDS_PER_MINUTE ? t.text("check.lessThanMinute") : FormatUtil.secondsToTime(seconds, t);
    }
}
