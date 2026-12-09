/*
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
package com.jagrosh.vortex.automod;

import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.Permission;
import java.util.stream.Collectors;
import java.util.List;
import java.util.Collections;
import com.jagrosh.vortex.utils.LogUtil;
import com.jagrosh.vortex.database.managers.GuildToggleManager.GuildToggle;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.i18n.Localizer;
import java.util.EnumSet;
import java.util.Set;
import net.dv8tion.jda.api.audit.ActionType;
import net.dv8tion.jda.api.audit.AuditLogEntry;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.guild.GuildAuditLogEntryCreateEvent;

/**
 * サーバーを壊す操作（チャンネルやロールの大量の削除・作成、大量のBAN・キックなど）を、短い時間に繰り返した人がいたら、
 * モデレーションログのチャンネルで知らせる。既定では知らせるだけで、その人の権限には触らない（正当な管理者を誤って止めないため）。
 * 隔離を有効にしたサーバーでは、信頼する人（TrustedMembers）以外について、危険な権限を持つロールを外す。
 */
public class NukeWatcher
{
    // 操作を数える時間の幅
    private final static int WINDOW_SECONDS = 60;
    // サーバーを壊すのに使われる操作
    private final static Set<ActionType> DESTRUCTIVE_ACTIONS = EnumSet.of(ActionType.CHANNEL_DELETE, ActionType.CHANNEL_CREATE, 
            ActionType.ROLE_DELETE, ActionType.ROLE_CREATE, ActionType.BAN, ActionType.KICK, ActionType.PRUNE, 
            ActionType.WEBHOOK_CREATE, ActionType.WEBHOOK_REMOVE, ActionType.EMOJI_DELETE, ActionType.STICKER_DELETE);
    
    // サーバーを壊すのに使える権限。隔離では、これを持つロールを外す
    private final static Set<Permission> DANGEROUS_PERMISSIONS = EnumSet.of(Permission.ADMINISTRATOR, Permission.MANAGE_SERVER, 
            Permission.MANAGE_CHANNEL, Permission.MANAGE_ROLES, Permission.MANAGE_WEBHOOKS, Permission.BAN_MEMBERS, Permission.KICK_MEMBERS);
    
    private final Vortex vortex;
    // 1つのサーバーで知らせを出す間隔の下限。知らせが続いてモデレーションログが埋まると、
    // ケース番号を履歴から探せなくなるので、間を空ける
    private final static int ALERT_INTERVAL_SECONDS = 600;
    private final RateWindow recentActions = new RateWindow(WINDOW_SECONDS * 1000L);
    private final RateWindow recentAlerts = new RateWindow(ALERT_INTERVAL_SECONDS * 1000L);
    
    public NukeWatcher(Vortex vortex)
    {
        this.vortex = vortex;
    }
    
    public void onAuditLogEntry(GuildAuditLogEntryCreateEvent event)
    {
        Guild guild = event.getGuild();
        AuditLogEntry entry = event.getEntry();
        int limit = vortex.getDatabase().protection.getSettings(guild).nukeAlertActions();
        // Bot自身の操作（処罰やレイドモードのキック）は数えない
        if(limit == 0 || !DESTRUCTIVE_ACTIONS.contains(entry.getType()) || entry.getUserIdLong() == guild.getSelfMember().getIdLong())
            return;
        String actor = guild.getId() + ":" + entry.getUserId();
        int recent = recentActions.add(actor, entry.getTimeCreated().toInstant().toEpochMilli(), 1);
        if(recent <= limit)
            return;
        // 同じ人について、操作のたびに対処しないよう、数え直す
        recentActions.reset(actor);
        Localizer t = vortex.localizer(guild);
        String who = "<@" + entry.getUserId() + "> (ID:" + entry.getUserId() + ")";
        String detected = t.text("nukealert.alert", who, recent, WINDOW_SECONDS, entry.getType().name());
        boolean quarantines = vortex.getDatabase().toggles.isEnabled(guild, GuildToggle.NUKE_QUARANTINE);
        if(quarantines && !TrustedMembers.isTrusted(guild, entry.getUserIdLong()))
        {
            // 対処したときは、間隔を空けずに必ず知らせる（外したロールを、誤検知のときに戻せるようにする）
            vortex.getModLogger().postAlert(guild, detected + "\n" + quarantine(guild, entry.getUserIdLong(), t));
            return;
        }
        boolean alertedRecently = recentAlerts.add(guild.getId(), entry.getTimeCreated().toInstant().toEpochMilli(), 1) > 1;
        if(!alertedRecently)
            vortex.getModLogger().postAlert(guild, detected + "\n" + t.text("nukealert.noAction"));
    }
    
    /**
     * 危険な権限を持つロールをその人から外す。Botはロールを外せないので、キックする。
     * 
     * @return 何をしたかを、サーバーの言語で書いた文
     */
    private String quarantine(Guild guild, long userId, Localizer t)
    {
        Member member = guild.getMemberById(userId);
        if(member == null)
            return t.text("nukealert.noAction");
        String audit = LogUtil.auditReasonFormat(guild.getSelfMember(), t.text("nukealert.reason"));
        if(member.getUser().isBot())
        {
            if(!guild.getSelfMember().hasPermission(Permission.KICK_MEMBERS))
                return t.text("nukealert.cannotAct");
            guild.kick(member).reason(audit).queue(success -> {}, failure -> {});
            return t.text("nukealert.kickedBot");
        }
        List<Role> dangerous = member.getRoles().stream()
                .filter(role -> !role.isManaged() && guild.getSelfMember().canInteract(role) && hasDangerousPermission(role))
                .toList();
        if(dangerous.isEmpty() || !guild.getSelfMember().hasPermission(Permission.MANAGE_ROLES))
            return t.text("nukealert.cannotAct");
        guild.modifyMemberRoles(member, Collections.emptyList(), dangerous).reason(audit).queue(success -> {}, failure -> {});
        return t.text("nukealert.removedRoles", dangerous.stream()
                .map(role -> "`" + role.getName() + "` (ID:" + role.getId() + ")").collect(Collectors.joining(", ")));
    }
    
    private static boolean hasDangerousPermission(Role role)
    {
        return DANGEROUS_PERMISSIONS.stream().anyMatch(role::hasPermission);
    }
}
