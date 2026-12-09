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
package com.jagrosh.vortex.commands.settings;

import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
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
            new SubcommandData("muterole", "Creates the 'Muted' role (or updates the existing one) and denies it in every channel")
        );
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        if(event.getSubcommandName().equals("automod"))
        {
            event.reply(setUpAutomod(event.getGuild())).queue();
            return;
        }
        if(!ensureBotPermissions(event, Permission.MANAGE_ROLES, Permission.MANAGE_PERMISSIONS))
            return;
        Role existing = vortex.getDatabase().settings.getSettings(event.getGuild()).getMutedRole(event.getGuild());
        if(existing != null && !event.getGuild().getSelfMember().canInteract(existing))
        {
            event.reply(Replies.error("I cannot interact with the existing '"+existing.getName()+"' role. Please move my role(s) higher and then try again.")).queue();
            return;
        }
        if(existing != null && !event.getMember().canInteract(existing))
        {
            event.reply(Replies.error("You do not have permission to interact with the existing '"+existing.getName()+"' role.")).queue();
            return;
        }
        // 全チャンネルの権限を書き換えるので時間がかかる。応答を保留して別スレッドで進める
        event.deferReply().queue();
        vortex.getThreadpool().execute(() -> event.getHook().sendMessage(setUpMutedRole(event.getGuild(), existing)).queue());
    }
    
    private String setUpAutomod(Guild guild)
    {
        if(!vortex.getDatabase().actions.hasPunishments(guild))
            return Replies.error("Please set at least one punishment first (`/punishment`). Without punishments, strikes have no effect.");
        AutomodManager automod = vortex.getDatabase().automod;
        AutomodSettings current = automod.getSettings(guild);
        List<String> applied = new ArrayList<>();
        if(current.inviteStrikes == 0)
        {
            automod.setInviteStrikes(guild, DEFAULT_INVITE_STRIKES);
            applied.add("Anti-invite set to `"+DEFAULT_INVITE_STRIKES+"` strikes");
        }
        if(current.refStrikes == 0)
        {
            automod.setRefStrikes(guild, DEFAULT_REFERRAL_STRIKES);
            applied.add("Anti-referral set to `"+DEFAULT_REFERRAL_STRIKES+"` strikes");
        }
        if(!current.useAntiDuplicate())
        {
            automod.setDupeSettings(guild, DEFAULT_DUPLICATE_STRIKES, DEFAULT_DUPLICATE_DELETE_THRESHOLD, DEFAULT_DUPLICATE_STRIKE_THRESHOLD);
            applied.add("Anti-duplicate will start deleting at duplicate `"+DEFAULT_DUPLICATE_DELETE_THRESHOLD+"`, and will assign `"
                    +DEFAULT_DUPLICATE_STRIKES+"` strike each duplicate starting at duplicate `"+DEFAULT_DUPLICATE_STRIKE_THRESHOLD+"`");
        }
        if(current.copypastaStrikes == 0)
        {
            automod.setCopypastaStrikes(guild, DEFAULT_COPYPASTA_STRIKES);
            applied.add("Anti-copypasta set to `"+DEFAULT_COPYPASTA_STRIKES+"` strikes");
        }
        if(current.maxMentions == 0)
        {
            automod.setMaxMentions(guild, DEFAULT_MAX_MENTIONS);
            applied.add("Maximum mentions set to `"+DEFAULT_MAX_MENTIONS+"` mentions");
        }
        if(current.maxRoleMentions == 0)
        {
            automod.setMaxRoleMentions(guild, DEFAULT_MAX_ROLE_MENTIONS);
            applied.add("Maximum role mentions set to `"+DEFAULT_MAX_ROLE_MENTIONS+"` mentions");
        }
        if(current.maxLines == 0)
        {
            automod.setMaxLines(guild, DEFAULT_MAX_LINES);
            applied.add("Maximum lines set to `"+DEFAULT_MAX_LINES+"` lines");
        }
        if(!current.useAutoRaidMode())
        {
            automod.setAutoRaidMode(guild, DEFAULT_RAID_JOINS, DEFAULT_RAID_SECONDS);
            applied.add("Anti-Raid Mode will activate upon `"+DEFAULT_RAID_JOINS+"` joins in `"+DEFAULT_RAID_SECONDS+"` seconds");
        }
        if(current.dehoistChar == (char)0)
        {
            automod.setDehoistChar(guild, DEFAULT_DEHOIST_CHARACTER);
            applied.add("Names starting with `"+DEFAULT_DEHOIST_CHARACTER+"` will be dehoisted");
        }
        StringBuilder message = new StringBuilder("**Automod setup complete!**");
        applied.forEach(line -> message.append("\n").append(Constants.SUCCESS).append(" ").append(line));
        message.append("\n").append(Constants.WARNING).append(" Any settings not shown here were not set due to being already set. See <")
                .append(Constants.Wiki.AUTOMOD).append("> for more information about the automod.");
        return message.toString();
    }
    
    /**
     * @param existing 既にあるミュートロール。無ければnull（新しく作る）
     */
    private String setUpMutedRole(Guild guild, Role existing)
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
            return Replies.success("Muted role setup has completed! The '"+mutedRole.getName()+"' role is denied in `"+updated+"` channels.");
        }
        catch(RuntimeException failure)
        {
            return Replies.error("An error occurred setting up the Muted role. Please check that I have the Manage Roles and Manage Permissions "
                    + "permissions in every channel and that the Muted role is below my roles.");
        }
    }
}
