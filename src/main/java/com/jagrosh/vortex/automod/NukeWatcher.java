/*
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

import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.utils.FormatUtil;
import java.util.EnumSet;
import java.util.Set;
import net.dv8tion.jda.api.audit.ActionType;
import net.dv8tion.jda.api.audit.AuditLogEntry;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.guild.GuildAuditLogEntryCreateEvent;

/**
 * サーバーを壊す操作（チャンネルやロールの大量の削除・作成、大量のBAN・キックなど）を、短い時間に繰り返した人がいたら、
 * モデレーションログのチャンネルで知らせる。知らせるだけで、その人の権限には触らない（正当な管理者を誤って止めないため）。
 */
public class NukeWatcher
{
    // 操作を数える時間の幅
    private final static int WINDOW_SECONDS = 60;
    // サーバーを壊すのに使われる操作
    private final static Set<ActionType> DESTRUCTIVE_ACTIONS = EnumSet.of(ActionType.CHANNEL_DELETE, ActionType.CHANNEL_CREATE, 
            ActionType.ROLE_DELETE, ActionType.ROLE_CREATE, ActionType.BAN, ActionType.KICK, ActionType.PRUNE, 
            ActionType.WEBHOOK_CREATE, ActionType.WEBHOOK_REMOVE, ActionType.EMOJI_DELETE, ActionType.STICKER_DELETE);
    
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
        // 同じ人について、操作のたびに知らせないよう、数え直す
        recentActions.reset(actor);
        TextChannel modlog = vortex.getDatabase().settings.getSettings(guild).getModLogChannel(guild);
        if(modlog == null || !modlog.canTalk())
            return;
        boolean alertedRecently = recentAlerts.add(guild.getId(), entry.getTimeCreated().toInstant().toEpochMilli(), 1) > 1;
        if(alertedRecently)
            return;
        Localizer t = vortex.localizer(guild);
        modlog.sendMessage(FormatUtil.filterEveryone(Constants.WARNING + " " + t.text("nukealert.alert", 
                "<@" + entry.getUserId() + "> (ID:" + entry.getUserId() + ")", recent, WINDOW_SECONDS, entry.getType().name())))
                .setAllowedMentions(Set.of()).queue(sent -> {}, failure -> {});
    }
}
