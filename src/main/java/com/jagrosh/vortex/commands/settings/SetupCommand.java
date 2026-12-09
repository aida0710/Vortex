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
package com.jagrosh.vortex.commands.settings;

import com.jagrosh.vortex.utils.LogUtil;
import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.database.managers.AutomodManager;
import com.jagrosh.vortex.database.managers.AutomodManager.AutomodSettings;
import java.util.ArrayList;
import java.util.List;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.attribute.IPermissionContainer;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

/**
 * まとめて行う初期設定。AutoModの推奨値の適用と、ミュートロールの作成。
 */
public class SetupCommand extends AdminCommand
{
    private final static String MUTED_ROLE_NAME = "Muted";
    // ミュートロールで拒否する権限。発言（スレッド内を含む）・リアクション・スレッドの作成・ボイスへの参加と発言
    private final static Permission[] MUTED_DENIED_PERMISSIONS = {Permission.MESSAGE_SEND, Permission.MESSAGE_SEND_IN_THREADS, 
            Permission.MESSAGE_ADD_REACTION, Permission.CREATE_PUBLIC_THREADS, Permission.CREATE_PRIVATE_THREADS, 
            Permission.VOICE_CONNECT, Permission.VOICE_SPEAK};
    
    // /setup automod で入れる推奨値
    private final static String EXTERNAL_APPS_SUBCOMMAND = "externalapps";
    private final static int DEFAULT_INVITE_STRIKES = 2;
    private final static int DEFAULT_REFERRAL_STRIKES = 3;
    private final static int DEFAULT_COPYPASTA_STRIKES = 1;
    private final static int DEFAULT_DUPLICATE_STRIKES = 1;
    private final static int DEFAULT_DUPLICATE_DELETE_THRESHOLD = 2;
    private final static int DEFAULT_DUPLICATE_STRIKE_THRESHOLD = 4;
    private final static int DEFAULT_MAX_MENTIONS = 10;
    private final static int DEFAULT_MAX_ROLE_MENTIONS = 4;
    private final static int DEFAULT_MAX_LINES = 10;
    private final static int DEFAULT_RAID_JOINS = 10;
    private final static int DEFAULT_RAID_SECONDS = 10;
    private final static char DEFAULT_DEHOIST_CHARACTER = '!';
    
    public SetupCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("setup", "Sets up a feature with recommended settings").addSubcommands(
            new SubcommandData("automod", "Enables the recommended automod settings; settings already made are kept"),
            new SubcommandData("muterole", "Creates the 'Muted' role (or updates the existing one) and denies it in every channel"),
            new SubcommandData(EXTERNAL_APPS_SUBCOMMAND, "Removes the Use External Apps permission from @everyone to stop spam through user-installed apps")
        );
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        if(event.getSubcommandName().equals("automod"))
        {
            event.reply(setUpAutomod(t, event.getGuild())).queue();
            return;
        }
        if(event.getSubcommandName().equals(EXTERNAL_APPS_SUBCOMMAND))
        {
            removeExternalAppsFromEveryone(event);
            return;
        }
        if(!ensureBotPermissions(event, Permission.MANAGE_ROLES, Permission.MANAGE_PERMISSIONS))
            return;
        Role existing = vortex.getDatabase().settings.getSettings(event.getGuild()).getMutedRole(event.getGuild());
        if(existing != null && !event.getGuild().getSelfMember().canInteract(existing))
        {
            event.reply(Replies.error(t.text("setup.existingRoleAboveBot", existing.getName()))).queue();
            return;
        }
        if(existing != null && !event.getMember().canInteract(existing))
        {
            event.reply(Replies.error(t.text("setup.existingRoleAboveYou", existing.getName()))).queue();
            return;
        }
        // 全チャンネルの権限を書き換えるので時間がかかる。応答を保留して別スレッドで進める
        event.deferReply().queue();
        runDeferred(event, () -> event.getHook().sendMessage(setUpMutedRole(t, event.getGuild(), existing)).queue());
    }
    
    /**
     * 利用者が自分のアカウントに入れたアプリ（外部アプリ）のコマンドを、このサーバーで全員に見える形では使えなくする。
     * 権限を外すと、外部アプリの応答は実行した本人にだけ見えるようになるので、スパムに使えなくなる。
     */
    private void removeExternalAppsFromEveryone(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        // Discordは、Bot自身が持っていない権限を、Botにロールから外させない
        if(!ensureBotPermissions(event, Permission.MANAGE_ROLES, Permission.USE_EXTERNAL_APPLICATIONS))
            return;
        Role everyone = event.getGuild().getPublicRole();
        if(!everyone.hasPermission(Permission.USE_EXTERNAL_APPLICATIONS))
        {
            event.reply(Replies.success(t.text("setup.externalAppsAlreadyOff"))).queue();
            return;
        }
        everyone.getManager().revokePermissions(Permission.USE_EXTERNAL_APPLICATIONS)
                .reason(LogUtil.auditReasonFormat(event.getMember(), "Setup: external apps")).queue(
                done -> event.reply(Replies.success(t.text("setup.externalAppsOff"))).queue(), 
                failure -> event.reply(Replies.error(t.text("setup.externalAppsFailed"))).queue());
    }
    
    private String setUpAutomod(Localizer t, Guild guild)
    {
        if(!vortex.getDatabase().actions.hasPunishments(guild))
            return Replies.error(t.text("setup.needsPunishment"));
        AutomodManager automod = vortex.getDatabase().automod;
        AutomodSettings current = automod.getSettings(guild);
        List<String> applied = new ArrayList<>();
        if(current.inviteStrikes == 0)
        {
            automod.setInviteStrikes(guild, DEFAULT_INVITE_STRIKES);
            applied.add(t.text("setup.invites", DEFAULT_INVITE_STRIKES));
        }
        if(current.refStrikes == 0)
        {
            automod.setRefStrikes(guild, DEFAULT_REFERRAL_STRIKES);
            applied.add(t.text("setup.referrals", DEFAULT_REFERRAL_STRIKES));
        }
        if(!current.useAntiDuplicate())
        {
            automod.setDupeSettings(guild, DEFAULT_DUPLICATE_STRIKES, DEFAULT_DUPLICATE_DELETE_THRESHOLD, DEFAULT_DUPLICATE_STRIKE_THRESHOLD);
            applied.add(t.text("setup.duplicates", DEFAULT_DUPLICATE_DELETE_THRESHOLD, DEFAULT_DUPLICATE_STRIKES, DEFAULT_DUPLICATE_STRIKE_THRESHOLD));
        }
        if(current.copypastaStrikes == 0)
        {
            automod.setCopypastaStrikes(guild, DEFAULT_COPYPASTA_STRIKES);
            applied.add(t.text("setup.copypastas", DEFAULT_COPYPASTA_STRIKES));
        }
        if(current.maxMentions == 0)
        {
            automod.setMaxMentions(guild, DEFAULT_MAX_MENTIONS);
            applied.add(t.text("setup.maxMentions", DEFAULT_MAX_MENTIONS));
        }
        if(current.maxRoleMentions == 0)
        {
            automod.setMaxRoleMentions(guild, DEFAULT_MAX_ROLE_MENTIONS);
            applied.add(t.text("setup.maxRoleMentions", DEFAULT_MAX_ROLE_MENTIONS));
        }
        if(current.maxLines == 0)
        {
            automod.setMaxLines(guild, DEFAULT_MAX_LINES);
            applied.add(t.text("setup.maxLines", DEFAULT_MAX_LINES));
        }
        if(!current.useAutoRaidMode())
        {
            automod.setAutoRaidMode(guild, DEFAULT_RAID_JOINS, DEFAULT_RAID_SECONDS);
            applied.add(t.text("setup.autoRaid", DEFAULT_RAID_JOINS, DEFAULT_RAID_SECONDS));
        }
        if(current.dehoistChar == (char)0)
        {
            automod.setDehoistChar(guild, DEFAULT_DEHOIST_CHARACTER);
            applied.add(t.text("setup.dehoist", DEFAULT_DEHOIST_CHARACTER));
        }
        StringBuilder message = new StringBuilder(t.text("setup.automodComplete"));
        applied.forEach(line -> message.append("\n").append(Constants.SUCCESS).append(" ").append(line));
        message.append("\n").append(Constants.WARNING).append(" ").append(t.text("setup.automodSkipped"));
        return message.toString();
    }
    
    /**
     * @param existing 既にあるミュートロール。無ければnull（新しく作る）
     */
    private String setUpMutedRole(Localizer t, Guild guild, Role existing)
    {
        try
        {
            Role mutedRole = existing != null ? existing 
                    : guild.createRole().setName(MUTED_ROLE_NAME).setPermissions(Permission.EMPTY_PERMISSIONS).complete();
            int updated = 0;
            // スレッドとフォーラムの投稿は権限の設定を持たず、親チャンネルの設定に従う
            for(GuildChannel channel: guild.getChannels())
            {
                if(channel instanceof IPermissionContainer container)
                {
                    container.upsertPermissionOverride(mutedRole).deny(MUTED_DENIED_PERMISSIONS).complete();
                    updated++;
                }
            }
            vortex.getDatabase().settings.setMutedRole(guild, mutedRole);
            return Replies.success(t.text("setup.mutedRoleDone", mutedRole.getName(), updated));
        }
        catch(RuntimeException failure)
        {
            return Replies.error(t.text("setup.mutedRoleFailed"));
        }
    }
}
