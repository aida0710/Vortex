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
package com.jagrosh.vortex.moderation;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.utils.LogUtil;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.UserSnowflake;
import net.dv8tion.jda.api.requests.restaction.AuditableRestAction;

/**
 * モデレーターの指示による処罰（BAN、キック、ミュートなど）を実行する。
 * 対象ごとの可否の確認（ロールの上下関係、モデレーターロール）と、期限つきの処罰の記録をここで行う。
 * スラッシュコマンドとWebの設定画面は、どちらもここを呼ぶ。
 */
public class ModerationService
{
    // 通常のBANと同時に消す、対象の直近のメッセージの日数
    public final static int BAN_DELETE_DAYS = 1;
    // ソフトBAN（BANしてすぐ解除）で、BANが反映されるのを待つ秒数
    private final static int SOFTBAN_UNBAN_DELAY_SECONDS = 4;
    // Discordのタイムアウトの上限は28日。JDAは「今から28日より前」だけを受け付けるので、1分短くする
    private final static int MAX_TIMEOUT_MINUTES = Member.MAX_TIME_OUT_LENGTH*24*60 - 1;
    
    private final Vortex vortex;
    
    public ModerationService(Vortex vortex)
    {
        this.vortex = vortex;
    }
    
    public enum Status
    {
        DONE,
        /** Discordへのリクエストが失敗した */
        FAILED,
        /** モデレーターのロールが対象より上でない */
        MODERATOR_CANNOT_INTERACT,
        /** Botのロールが対象より上でない */
        BOT_CANNOT_INTERACT,
        /** 対象がモデレーターロールを持っている */
        TARGET_IS_MODERATOR,
        NOT_IN_GUILD,
        ALREADY_MUTED,
        NOT_MUTED
    }
    
    public record Result(long userId, Status status) {}
    
    /**
     * @param minutes    BANの期間（分）。0なら無期限
     * @param deleteDays 同時に消す、対象の直近のメッセージの日数
     */
    public CompletableFuture<Result> ban(Member moderator, long userId, int minutes, int deleteDays, String reason)
    {
        Guild guild = moderator.getGuild();
        Status refusal = refusalFor(moderator, guild.getMemberById(userId));
        if(refusal != null)
            return refused(userId, refusal);
        String audit = LogUtil.auditReasonFormat(moderator, minutes, reason);
        return submit(userId, guild.ban(UserSnowflake.fromId(userId), deleteDays, TimeUnit.DAYS).reason(audit), () -> 
        {
            if(minutes > 0)
                vortex.getDatabase().tempbans.setBan(guild, userId, Instant.now().plus(minutes, ChronoUnit.MINUTES));
            else
                vortex.getDatabase().tempbans.clearBan(guild, userId);
        });
    }
    
    /**
     * BANしてすぐ解除する。対象の直近のメッセージを消してサーバーから出すが、入り直しはできる。
     */
    public CompletableFuture<Result> softban(Member moderator, long userId, String reason)
    {
        Guild guild = moderator.getGuild();
        Member target = guild.getMemberById(userId);
        if(target == null)
            return refused(userId, Status.NOT_IN_GUILD);
        Status refusal = refusalFor(moderator, target);
        if(refusal != null)
            return refused(userId, refusal);
        String unbanAudit = LogUtil.auditReasonFormat(moderator, "Softban Unban");
        return submit(userId, guild.ban(target, BAN_DELETE_DAYS, TimeUnit.DAYS).reason(LogUtil.auditReasonFormat(moderator, reason)), 
                () -> guild.unban(target).reason(unbanAudit).queueAfter(SOFTBAN_UNBAN_DELAY_SECONDS, TimeUnit.SECONDS));
    }
    
    public CompletableFuture<Result> kick(Member moderator, long userId, String reason)
    {
        Guild guild = moderator.getGuild();
        Member target = guild.getMemberById(userId);
        if(target == null)
            return refused(userId, Status.NOT_IN_GUILD);
        Status refusal = refusalFor(moderator, target);
        if(refusal != null)
            return refused(userId, refusal);
        return submit(userId, guild.kick(target).reason(LogUtil.auditReasonFormat(moderator, reason)), () -> {});
    }
    
    public CompletableFuture<Result> unban(Member moderator, long userId, String reason)
    {
        Guild guild = moderator.getGuild();
        return submit(userId, guild.unban(UserSnowflake.fromId(userId)).reason(LogUtil.auditReasonFormat(moderator, reason)), 
                () -> vortex.getDatabase().tempbans.clearBan(guild, userId));
    }
    
    /**
     * ミュートロールが設定されていればロールを付け、無ければタイムアウトを使う。
     *
     * @param minutes ミュートの期間（分）。0なら無期限（タイムアウトのときは上限の28日）
     */
    public CompletableFuture<Result> mute(Member moderator, long userId, int minutes, String reason)
    {
        Guild guild = moderator.getGuild();
        Member target = guild.getMemberById(userId);
        if(target == null)
            return refused(userId, Status.NOT_IN_GUILD);
        Status refusal = refusalFor(moderator, target);
        if(refusal != null)
            return refused(userId, refusal);
        String audit = LogUtil.auditReasonFormat(moderator, minutes, reason);
        Role mutedRole = mutedRoleOf(guild);
        if(mutedRole == null)
        {
            if(target.isTimedOut())
                return refused(userId, Status.ALREADY_MUTED);
            int timeoutMinutes = minutes == 0 ? MAX_TIMEOUT_MINUTES : Math.min(minutes, MAX_TIMEOUT_MINUTES);
            return submit(userId, guild.timeoutFor(target, Duration.ofMinutes(timeoutMinutes)).reason(audit), () -> {});
        }
        if(target.getRoles().contains(mutedRole))
            return refused(userId, Status.ALREADY_MUTED);
        Instant finish = minutes == 0 ? Instant.MAX : Instant.now().plus(minutes, ChronoUnit.MINUTES);
        return submit(userId, guild.addRoleToMember(target, mutedRole).reason(audit), 
                () -> vortex.getDatabase().tempmutes.overrideMute(guild, userId, finish));
    }
    
    public CompletableFuture<Result> unmute(Member moderator, long userId, String reason)
    {
        Guild guild = moderator.getGuild();
        Member target = guild.getMemberById(userId);
        if(target == null)
            return refused(userId, Status.NOT_IN_GUILD);
        Status refusal = refusalFor(moderator, target);
        if(refusal != null)
            return refused(userId, refusal);
        String audit = LogUtil.auditReasonFormat(moderator, reason);
        Role mutedRole = mutedRoleOf(guild);
        boolean hasMutedRole = mutedRole != null && target.getRoles().contains(mutedRole);
        if(!hasMutedRole && !target.isTimedOut())
            return refused(userId, Status.NOT_MUTED);
        // ミュートロールとタイムアウトの両方が付いていることがある（設定を切り替えたあとなど）ので、付いているものを両方外す
        AuditableRestAction<Void> removal = hasMutedRole ? guild.removeRoleFromMember(target, mutedRole).reason(audit) : guild.removeTimeout(target).reason(audit);
        return submit(userId, removal, () -> 
        {
            vortex.getDatabase().tempmutes.removeMute(guild, userId);
            if(hasMutedRole && target.isTimedOut())
                guild.removeTimeout(target).reason(audit).queue();
        });
    }
    
    /**
     * @return ミュートに使うロール。nullならタイムアウトを使う
     */
    public Role mutedRoleOf(Guild guild)
    {
        return vortex.getDatabase().settings.getSettings(guild).getMutedRole(guild);
    }
    
    /**
     * @return このサーバーでミュート・ミュート解除をするのにBotに必要な権限
     */
    public Permission mutePermissionFor(Guild guild)
    {
        return mutedRoleOf(guild) == null ? Permission.MODERATE_MEMBERS : Permission.MANAGE_ROLES;
    }
    
    /**
     * @param target 対象のメンバー。サーバーにいない相手（IDだけでBANするときなど）はnull
     * @return 処罰できない理由。処罰してよければnull
     */
    public Status refusalFor(Member moderator, Member target)
    {
        if(target == null)
            return null;
        if(!moderator.canInteract(target))
            return Status.MODERATOR_CANNOT_INTERACT;
        if(!moderator.getGuild().getSelfMember().canInteract(target))
            return Status.BOT_CANNOT_INTERACT;
        Role moderatorRole = vortex.getDatabase().settings.getSettings(moderator.getGuild()).getModeratorRole(moderator.getGuild());
        if(moderatorRole != null && target.getRoles().contains(moderatorRole))
            return Status.TARGET_IS_MODERATOR;
        return null;
    }
    
    private static CompletableFuture<Result> refused(long userId, Status refusal)
    {
        return CompletableFuture.completedFuture(new Result(userId, refusal));
    }
    
    private static CompletableFuture<Result> submit(long userId, AuditableRestAction<Void> action, Runnable afterSuccess)
    {
        return action.submit().handle((success, failure) -> 
        {
            if(failure != null)
                return new Result(userId, Status.FAILED);
            afterSuccess.run();
            return new Result(userId, Status.DONE);
        });
    }
}
