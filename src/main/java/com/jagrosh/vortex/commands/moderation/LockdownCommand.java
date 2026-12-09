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
package com.jagrosh.vortex.commands.moderation;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.moderation.LockdownPermissions;
import com.jagrosh.vortex.utils.LogUtil;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.PermissionOverride;
import net.dv8tion.jda.api.entities.channel.attribute.IPermissionContainer;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.exceptions.PermissionException;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * チャンネルのロックダウン。@everyone の発言を止め、解除のときにロックダウン前の権限へ戻す。
 */
public class LockdownCommand extends ModeratorCommand
{
    private final static String STATE_OPTION = "state";
    private final static String CHANNEL_OPTION = "channel";
    private final static String REASON_OPTION = "reason";
    private final static String ON = "on";
    private final static String OFF = "off";
    
    public LockdownCommand(Vortex vortex)
    {
        super(vortex, Permission.MANAGE_CHANNEL);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("lockdown", "Stops or restores @everyone's ability to send messages in a channel")
                .addOptions(new OptionData(OptionType.STRING, STATE_OPTION, "Lock the channel (on) or restore it (off)", true)
                        .addChoice(ON, ON).addChoice(OFF, OFF))
                .addOption(OptionType.CHANNEL, CHANNEL_OPTION, "Channel to lock or restore (this channel if omitted)", false)
                .addOption(OptionType.STRING, REASON_OPTION, "Reason, recorded in the audit log", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        GuildChannel channel = event.getOption(CHANNEL_OPTION, event.getGuildChannel(), OptionMapping::getAsChannel);
        if(!(channel instanceof IPermissionContainer container))
        {
            event.reply(Replies.error(t.text("lockdown.unsupportedChannel"))).setEphemeral(true).queue();
            return;
        }
        // Discordは、Bot自身がそのチャンネルで持っていない権限の上書きを、Botに変えさせない
        if(!event.getGuild().getSelfMember().hasPermission(channel, Permission.MANAGE_PERMISSIONS, Permission.VIEW_CHANNEL)
                || !event.getGuild().getSelfMember().hasPermission(channel, Permission.getPermissions(LockdownPermissions.LOCKED)))
        {
            event.reply(Replies.error(t.text("lockdown.botCannotManage", channel.getAsMention()))).setEphemeral(true).queue();
            return;
        }
        String audit = LogUtil.auditReasonFormat(event.getMember(), event.getOption(REASON_OPTION, "", OptionMapping::getAsString));
        if(event.getOption(STATE_OPTION, OptionMapping::getAsString).equals(ON))
            lock(event, container, audit);
        else
            unlock(event, container, audit);
    }
    
    private void lock(SlashCommandInteractionEvent event, IPermissionContainer channel, String audit)
    {
        Localizer t = text(event);
        if(vortex.getDatabase().lockdowns.getLockdown(channel) != null)
        {
            event.reply(Replies.warning(t.text("lockdown.alreadyLocked", channel.getAsMention()))).queue();
            return;
        }
        PermissionOverride everyone = channel.getPermissionOverride(event.getGuild().getPublicRole());
        LockdownPermissions before = LockdownPermissions.before(
                everyone == null ? 0 : everyone.getAllowedRaw(), everyone == null ? 0 : everyone.getDeniedRaw());
        if(before.wasAlreadyLocked())
        {
            event.reply(Replies.warning(t.text("lockdown.nothingToLock", channel.getAsMention()))).queue();
            return;
        }
        // 先に前の状態を保存する。権限を変えたあとで保存に失敗すると、戻せなくなるため
        vortex.getDatabase().lockdowns.saveLockdown(channel, before);
        Runnable forgetAndReportFailure = () -> 
        {
            vortex.getDatabase().lockdowns.removeLockdown(channel);
            event.reply(Replies.error(t.text("lockdown.failed", channel.getAsMention()))).queue();
        };
        try
        {
            channel.upsertPermissionOverride(event.getGuild().getPublicRole()).deny(LockdownPermissions.LOCKED).reason(audit).queue(
                    done -> event.reply(Replies.success(t.text("lockdown.locked", channel.getAsMention()))).queue(), 
                    failure -> forgetAndReportFailure.run());
        }
        catch(PermissionException refusedBeforeSending)
        {
            // 権限を変えられなかったのに「ロックダウン中」の記録だけが残ると、解除のときに変えていない権限を書き換えてしまう
            forgetAndReportFailure.run();
        }
    }
    
    private void unlock(SlashCommandInteractionEvent event, IPermissionContainer channel, String audit)
    {
        Localizer t = text(event);
        LockdownPermissions before = vortex.getDatabase().lockdowns.getLockdown(channel);
        if(before == null)
        {
            event.reply(Replies.warning(t.text("lockdown.notLocked", channel.getAsMention()))).queue();
            return;
        }
        // ロックダウンで触った権限だけを、ロックダウン前の状態（許可・拒否・指定なし）へ戻す。ほかの権限には触らない
        try
        {
            channel.upsertPermissionOverride(event.getGuild().getPublicRole())
                    .clear(LockdownPermissions.LOCKED).grant(before.allowedBefore()).deny(before.deniedBefore()).reason(audit).queue(
                    done -> 
                    {
                        vortex.getDatabase().lockdowns.removeLockdown(channel);
                        event.reply(Replies.success(t.text("lockdown.unlocked", channel.getAsMention()))).queue();
                    }, 
                    failure -> event.reply(Replies.error(t.text("lockdown.failed", channel.getAsMention()))).queue());
        }
        catch(PermissionException refusedBeforeSending)
        {
            // 記録は残す（権限を戻せていないので、あとでもう一度解除できるようにする）
            event.reply(Replies.error(t.text("lockdown.failed", channel.getAsMention()))).queue();
        }
    }
}
