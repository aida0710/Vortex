/*
 * Copyright 2018 John Grosh (john.a.grosh@gmail.com).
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
package com.jagrosh.vortex.automod;

import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.database.managers.PunishmentManager;
import com.jagrosh.vortex.database.managers.PunishmentManager.Punishment;
import com.jagrosh.vortex.utils.FormatUtil;
import com.jagrosh.vortex.utils.LogUtil;
import com.jagrosh.vortex.utils.OtherUtil;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.TimeUnit;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.User;

/**
 *
 * @author John Grosh (john.a.grosh@gmail.com)
 */
public class StrikeHandler
{
    private final static String STRIKE_FORMAT = Constants.WARNING+" You have received `%d` strikes in **%s** for: `%s`";
    private final static String PARDON_FORMAT = Constants.SUCCESS+" You have been pardoned `%d` strikes in **%s** for: `%s`";
    private final static String PUNISH_FORMAT = "\n%s You have been **%s** from **%s**";
    private final static String PUNISH_FORMAT_TIME = "\n%s You have been **%s** for %s from **%s**";
    
    // 処罰を設定できるストライク数の上限を十分に超えたら、それ以上数えても何も起きないので打ち切る
    private final static int STRIKES_IGNORED_ABOVE = PunishmentManager.MAX_STRIKES + 10;
    // BANと同時に消す、対象の直近のメッセージの日数（Discordの上限）
    private final static int BAN_DELETE_DAYS = 7;
    // ソフトBAN（BANしてすぐ解除）で、BANが反映されるのを待つ秒数
    private final static int SOFTBAN_UNBAN_DELAY_SECONDS = 4;
    // Discordのタイムアウトの上限は28日。JDAは「今から28日より前」だけを受け付けるので、1分短くする
    private final static int MAX_TIMEOUT_MINUTES = Member.MAX_TIME_OUT_LENGTH*24*60 - 1;
    
    private final Vortex vortex;
    
    public StrikeHandler(Vortex vortex)
    {
        this.vortex = vortex;
    }
    
    public void pardonStrikes(Member moderator, OffsetDateTime nowo, long targetId, int number, String reason)
    {
        int[] counts = vortex.getDatabase().strikes.removeStrikes(moderator.getGuild(), targetId, number);
        Member member = moderator.getGuild().getMemberById(targetId);
        User user = member == null ? vortex.getShardManager().getUserById(targetId) : member.getUser();
        if(user==null)
        {
            moderator.getJDA().retrieveUserById(targetId).queue(u -> vortex.getModLogger().postPardonCase(moderator, nowo, number, counts[0], counts[1], u, reason));
        }
        else
        {
            String dmmsg = String.format(PARDON_FORMAT, number, moderator.getGuild().getName(), reason);
            vortex.getModLogger().postPardonCase(moderator, nowo, number, counts[0], counts[1], user, reason);
            OtherUtil.safeDM(user, dmmsg, moderator.getGuild().getMemberById(targetId)!=null, ()->{});
        }
    }
    
    public void applyStrikes(Member moderator, OffsetDateTime nowo, User target, int number, String reason)
    {
        boolean isMember = moderator.getGuild().getMemberById(target.getIdLong())!=null;
        Instant now = nowo.toInstant();
        int[] counts = vortex.getDatabase().strikes.addStrikes(moderator.getGuild(), target.getIdLong(), number);
        if(counts[0]>STRIKES_IGNORED_ABOVE && counts[1]>STRIKES_IGNORED_ABOVE)
            return;
        List<Punishment> punishments = vortex.getDatabase().actions.getPunishments(moderator.getGuild(), counts[0], counts[1]);
        String dmmsg = String.format(STRIKE_FORMAT, number, moderator.getGuild().getName(), reason);
        if(punishments.isEmpty())
        {
            vortex.getModLogger().postStrikeCase(moderator, nowo, number, counts[0], counts[1], target, reason);
            OtherUtil.safeDM(target, dmmsg, isMember, ()->{});
        }
        else
        {
            String notimeaudit = LogUtil.auditStrikeReasonFormat(moderator, 0, counts[0], counts[1], reason);
            boolean canBan = moderator.getGuild().getSelfMember().hasPermission(Permission.BAN_MEMBERS);
            if(punishments.stream().anyMatch(p -> p.action==Action.BAN) && canBan)
            {
                OtherUtil.safeDM(target, dmmsg + punish(Action.BAN, moderator.getGuild()), isMember, 
                        () -> moderator.getGuild().ban(target, BAN_DELETE_DAYS, TimeUnit.DAYS).reason(notimeaudit).queue());
                vortex.getDatabase().tempbans.clearBan(moderator.getGuild(), target.getIdLong());
                return;
            }
            if(punishments.stream().anyMatch(p -> p.action==Action.SILENTBAN) && canBan)
            {
                OtherUtil.safeDM(target, dmmsg + punish(Action.SILENTBAN, moderator.getGuild()), isMember,
                        () -> moderator.getGuild().ban(target, 0, TimeUnit.DAYS).reason(notimeaudit).queue());
                vortex.getDatabase().tempbans.clearBan(moderator.getGuild(), target.getIdLong());
                return;
            }
            int muteDuration = 0;
            int banDuration = 0;
            for(Punishment p: punishments)
            {
                if(p.action==Action.MUTE)
                    muteDuration = Integer.MAX_VALUE;
                else if(p.action==Action.TEMPMUTE && p.time>muteDuration)
                    muteDuration = p.time;
                else if(p.action==Action.TEMPBAN && p.time>banDuration)
                    banDuration = p.time;
            }
            if(banDuration>0 && canBan)
            {
                int finalBanDuration = banDuration;
                OtherUtil.safeDM(target, dmmsg + punishTime(Action.TEMPBAN, moderator.getGuild(), banDuration), isMember, 
                        () -> moderator.getGuild().ban(target, BAN_DELETE_DAYS, TimeUnit.DAYS)
                                .reason(LogUtil.auditStrikeReasonFormat(moderator, finalBanDuration, counts[0], counts[1], reason)).queue());
                vortex.getDatabase().tempbans.setBan(moderator.getGuild(), target.getIdLong(), now.plus(banDuration, ChronoUnit.MINUTES));
                if(muteDuration>0)
                    vortex.getDatabase().tempmutes.setMute(moderator.getGuild(), target.getIdLong(), muteTime(now, muteDuration));
                return;
            }
            if(punishments.stream().anyMatch(p -> p.action==Action.SOFTBAN) && canBan)
            {
                OtherUtil.safeDM(target, dmmsg + punish(Action.SOFTBAN, moderator.getGuild()), isMember, 
                        () -> moderator.getGuild().ban(target, BAN_DELETE_DAYS, TimeUnit.DAYS).reason(notimeaudit).queue(
                                s -> moderator.getGuild().unban(target).reason(notimeaudit).queueAfter(SOFTBAN_UNBAN_DELAY_SECONDS, TimeUnit.SECONDS)));
                if(muteDuration>0)
                    vortex.getDatabase().tempmutes.setMute(moderator.getGuild(), target.getIdLong(), muteTime(now, muteDuration));
                return;
            }
            boolean canKick = moderator.getGuild().getSelfMember().hasPermission(Permission.KICK_MEMBERS);
            if(punishments.stream().anyMatch(p -> p.action==Action.KICK) && canKick)
            {
                if(moderator.getGuild().isMember(target))
                {
                    OtherUtil.safeDM(target, dmmsg + punish(Action.KICK, moderator.getGuild()), isMember, 
                        () -> moderator.getGuild().kick(target).reason(notimeaudit).queue());
                }
                else
                {
                    vortex.getModLogger().postStrikeCase(moderator, nowo, number, counts[0], counts[1], target, reason);
                }
                if(muteDuration>0)
                    vortex.getDatabase().tempmutes.setMute(moderator.getGuild(), target.getIdLong(), muteTime(now, muteDuration));
                return;
            }
            if(muteDuration>0)
                applyMute(moderator, nowo, target, muteDuration, counts, number, reason, dmmsg, isMember);
        }
    }
    
    /**
     * ストライクの処罰としてミュートする。ミュートロールがあればロールを付け、無ければタイムアウトを使う。
     * ミュートできなかったとき（権限不足、対象がサーバーにいない）は、ストライクの記録だけを残す。
     */
    private void applyMute(Member moderator, OffsetDateTime nowo, User target, int muteDuration, int[] counts, int number, String reason, String dmmsg, boolean isMember)
    {
        Guild guild = moderator.getGuild();
        boolean permanent = muteDuration==Integer.MAX_VALUE;
        Role muted = vortex.getDatabase().settings.getSettings(guild).getMutedRole(guild);
        Member mem = guild.getMember(target);
        String audit = permanent ? LogUtil.auditStrikeReasonFormat(moderator, 0, counts[0], counts[1], reason) 
                : LogUtil.auditStrikeReasonFormat(moderator, muteDuration, counts[0], counts[1], reason);
        String punishment = permanent ? punish(Action.MUTE, guild) : punishTime(Action.TEMPMUTE, guild, muteDuration);
        
        if(muted==null)
        {
            if(mem==null || !guild.getSelfMember().hasPermission(Permission.MODERATE_MEMBERS) || !guild.getSelfMember().canInteract(mem))
            {
                logStrikeOnly(moderator, nowo, target, counts, number, reason, dmmsg, isMember);
                return;
            }
            guild.timeoutFor(mem, Duration.ofMinutes(Math.min(muteDuration, MAX_TIMEOUT_MINUTES))).reason(audit).queue();
            OtherUtil.safeDM(target, dmmsg + punishment, isMember, ()->{});
            return;
        }
        
        if(!guild.getSelfMember().hasPermission(Permission.MANAGE_ROLES))
            return;
        vortex.getDatabase().tempmutes.setMute(guild, target.getIdLong(), muteTime(nowo.toInstant(), muteDuration));
        if(mem==null || !guild.getSelfMember().canInteract(muted))
        {
            logStrikeOnly(moderator, nowo, target, counts, number, reason, dmmsg, isMember);
            return;
        }
        if(mem.getRoles().contains(muted))
        {
            vortex.getModLogger().postPseudoCase(moderator, nowo, permanent ? Action.MUTE : Action.TEMPMUTE, target, 
                    permanent ? 0 : muteDuration, "["+counts[1]+" strikes] "+reason);
        }
        else
        {
            guild.addRoleToMember(mem, muted).reason(audit).queue();
        }
        OtherUtil.safeDM(target, dmmsg + punishment, isMember, ()->{});
    }
    
    private void logStrikeOnly(Member moderator, OffsetDateTime nowo, User target, int[] counts, int number, String reason, String dmmsg, boolean isMember)
    {
        vortex.getModLogger().postStrikeCase(moderator, nowo, number, counts[0], counts[1], target, reason);
        OtherUtil.safeDM(target, dmmsg, isMember, ()->{});
    }
    
    private static String punish(Action action, Guild guild)
    {
        return String.format(PUNISH_FORMAT, action.getEmoji(), action.getVerb(), guild.getName());
    }
    
    private static String punishTime(Action action, Guild guild, int minutes)
    {
        return String.format(PUNISH_FORMAT_TIME, action.getEmoji(), action.getVerb(), FormatUtil.secondsToTime(minutes*60), guild.getName());
    }
    
    private static Instant muteTime(Instant now, int minutes)
    {
        return minutes==Integer.MAX_VALUE ? Instant.MAX : now.plus(minutes, ChronoUnit.MINUTES);
    }
}
