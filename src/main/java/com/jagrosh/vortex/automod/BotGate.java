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

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.database.managers.GuildToggleManager.GuildToggle;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.utils.LogUtil;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.audit.ActionType;
import net.dv8tion.jda.api.audit.AuditLogEntry;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.UserSnowflake;
import net.dv8tion.jda.api.events.guild.GuildAuditLogEntryCreateEvent;

/**
 * 信頼する人（所有者と、Botより上のロールの人）以外が入れたBotを、すぐキックする。
 * 「サーバー管理」の権限を持つアカウントが乗っ取られて、荒らし用のBotを入れられるのを防ぐ。
 */
public class BotGate
{
    private final Vortex vortex;
    
    public BotGate(Vortex vortex)
    {
        this.vortex = vortex;
    }
    
    public void onAuditLogEntry(GuildAuditLogEntryCreateEvent event)
    {
        Guild guild = event.getGuild();
        AuditLogEntry entry = event.getEntry();
        if(entry.getType() != ActionType.BOT_ADD || !vortex.getDatabase().toggles.isEnabled(guild, GuildToggle.BOT_GATE))
            return;
        long addedBotId = entry.getTargetIdLong();
        if(addedBotId == guild.getSelfMember().getIdLong() || TrustedMembers.isTrusted(guild, entry.getUserIdLong()))
            return;
        Localizer t = vortex.localizer(guild);
        String bot = "<@" + addedBotId + "> (ID:" + addedBotId + ")";
        String adder = "<@" + entry.getUserId() + "> (ID:" + entry.getUserId() + ")";
        Member added = guild.getMemberById(addedBotId);
        boolean canKick = guild.getSelfMember().hasPermission(Permission.KICK_MEMBERS) && (added == null || guild.getSelfMember().canInteract(added));
        if(!canKick)
        {
            vortex.getModLogger().postAlert(guild, t.text("botgate.cannotKick", bot, adder));
            return;
        }
        String audit = LogUtil.auditReasonFormat(guild.getSelfMember(), t.text("botgate.reason"));
        guild.kick(UserSnowflake.fromId(addedBotId)).reason(audit).queue(
                kicked -> vortex.getModLogger().postAlert(guild, t.text("botgate.kicked", bot, adder)), 
                failure -> vortex.getModLogger().postAlert(guild, t.text("botgate.cannotKick", bot, adder)));
    }
}
