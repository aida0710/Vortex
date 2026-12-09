/*
 * Copyright 2018 John Grosh (jagrosh).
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
package com.jagrosh.vortex;

import com.jagrosh.vortex.logging.MessageCache.CachedMessage;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.JDA.ShardInfo;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.audit.ActionType;
import net.dv8tion.jda.api.audit.AuditLogKey;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.ThreadChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.events.GenericEvent;
import net.dv8tion.jda.api.events.channel.ChannelCreateEvent;
import net.dv8tion.jda.api.events.channel.update.ChannelUpdateNameEvent;
import net.dv8tion.jda.api.events.channel.update.ChannelUpdateSlowmodeEvent;
import net.dv8tion.jda.api.events.guild.GuildBanEvent;
import net.dv8tion.jda.api.events.guild.GuildJoinEvent;
import net.dv8tion.jda.api.events.guild.GuildUnbanEvent;
import net.dv8tion.jda.api.events.guild.GuildAuditLogEntryCreateEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRemoveEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRoleAddEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRoleRemoveEvent;
import net.dv8tion.jda.api.events.guild.member.update.GuildMemberUpdateNicknameEvent;
import net.dv8tion.jda.api.events.guild.member.update.GuildMemberUpdateTimeOutEvent;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent;
import net.dv8tion.jda.api.events.message.MessageBulkDeleteEvent;
import net.dv8tion.jda.api.events.message.MessageDeleteEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.message.MessageUpdateEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.events.user.update.UserUpdateAvatarEvent;
import net.dv8tion.jda.api.events.user.update.UserUpdateGlobalNameEvent;
import net.dv8tion.jda.api.events.user.update.UserUpdateNameEvent;
import net.dv8tion.jda.api.hooks.EventListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 *
 * @author John Grosh (john.a.grosh@gmail.com)
 */
public class Listener implements EventListener
{
    private final static Logger LOG = LoggerFactory.getLogger("Listener");
    // 控えの無いメッセージの更新イベントを「今の編集」と見なす、編集時刻からの猶予。
    // Discordは埋め込みの取り直しなどで、編集されていない古いメッセージの更新イベントも送ってくる
    private final static Duration RECENT_EDIT_WINDOW = Duration.ofMinutes(1);
    
    // スレッドの名前を変えた人を探すときに見る、監査ログの直近の件数
    private final static int RENAME_AUDIT_LOG_ENTRIES = 5;
    
    private final Vortex vortex;
    private final List<String> pruneTerms;
    
    public Listener(Vortex vortex)
    {
        this.vortex = vortex;
        this.pruneTerms = vortex.getConfig().getStringList("prune-terms");
    }

    @Override
    public void onEvent(GenericEvent event)
    {
        if (event instanceof MessageReceivedEvent received)
            onMessageReceived(received);
        else if (event instanceof MessageUpdateEvent updated)
            onMessageUpdate(updated);
        else if (event instanceof MessageDeleteEvent deleted)
            onMessageDelete(deleted);
        else if (event instanceof MessageBulkDeleteEvent bulkDeleted)
            onMessageBulkDelete(bulkDeleted);
        else if (event instanceof ChannelCreateEvent created)
        {
            if(created.getChannelType().isThread())
                onThreadCreate(created.getChannel().asThreadChannel());
        }
        else if (event instanceof ChannelUpdateNameEvent renamed)
        {
            if(renamed.getChannelType().isThread())
                onThreadRename(renamed.getChannel().asThreadChannel(), renamed.getOldValue());
        }
        else if (event instanceof GuildAuditLogEntryCreateEvent auditLogged)
        {
            vortex.getNukeWatcher().onAuditLogEntry(auditLogged);
            vortex.getBotGate().onAuditLogEntry(auditLogged);
        }
        else if (event instanceof GuildMemberJoinEvent joined)
        {
            // Log the join
            vortex.getBasicLogger().logGuildJoin(joined);
            
            // Perform automod on the newly-joined member
            vortex.getAutoMod().memberJoin(joined);
        }
        else if (event instanceof GuildMemberRemoveEvent removed)
        {
            // Log the member leaving
            vortex.getBasicLogger().logGuildLeave(removed);
            
            // Signal the modlogger because someone might have been kicked
            vortex.getModLogger().setNeedUpdate(removed.getGuild());
        }
        else if (event instanceof GuildBanEvent banned)
        {
            // Signal the modlogger because someone was banned
            vortex.getModLogger().setNeedUpdate(banned.getGuild());
        }
        else if (event instanceof GuildUnbanEvent unbanned)
        {
            // Signal the modlogger because someone was unbanned
            vortex.getDatabase().tempbans.clearBan(unbanned.getGuild(), unbanned.getUser().getIdLong());
            vortex.getModLogger().setNeedUpdate(unbanned.getGuild());
        }
        else if (event instanceof GuildMemberRoleAddEvent roleAdded)
        {
            // Signal the modlogger if someone was muted
            Role mRole = vortex.getDatabase().settings.getSettings(roleAdded.getGuild()).getMutedRole(roleAdded.getGuild());
            if(mRole != null && roleAdded.getRoles().contains(mRole))
                vortex.getModLogger().setNeedUpdate(roleAdded.getGuild());
        }
        else if (event instanceof GuildMemberRoleRemoveEvent roleRemoved)
        {
            // Signal the modlogger if someone was unmuted
            Role mRole = vortex.getDatabase().settings.getSettings(roleRemoved.getGuild()).getMutedRole(roleRemoved.getGuild());
            if(mRole != null && roleRemoved.getRoles().contains(mRole))
            {
                vortex.getDatabase().tempmutes.removeMute(roleRemoved.getGuild(), roleRemoved.getUser().getIdLong());
                vortex.getModLogger().setNeedUpdate(roleRemoved.getGuild());
            }
        }
        else if (event instanceof UserUpdateNameEvent nameChanged)
        {
            if(!nameChanged.getNewName().equals(nameChanged.getOldName()))
            {
                vortex.getBasicLogger().logNameChange(nameChanged);
                dehoistInMutualGuilds(nameChanged.getUser().getMutualGuilds(), nameChanged.getUser().getIdLong());
            }
        }
        else if (event instanceof UserUpdateGlobalNameEvent globalNameChanged)
        {
            if(!Objects.equals(globalNameChanged.getNewGlobalName(), globalNameChanged.getOldGlobalName()))
            {
                vortex.getBasicLogger().logGlobalNameChange(globalNameChanged);
                dehoistInMutualGuilds(globalNameChanged.getUser().getMutualGuilds(), globalNameChanged.getUser().getIdLong());
            }
        }
        else if (event instanceof GuildMemberUpdateNicknameEvent nicknameChanged)
        {
            vortex.getAutoMod().dehoist(nicknameChanged.getMember());
        }
        else if (event instanceof UserUpdateAvatarEvent avatarChanged)
        {
            // Log the avatar change
            if(!avatarChanged.getUser().isBot())
                vortex.getBasicLogger().logAvatarChange(avatarChanged);
        }
        else if (event instanceof GuildVoiceUpdateEvent voiceUpdated)
        {
            if(!voiceUpdated.getMember().getUser().isBot()) // ignore bots
                vortex.getBasicLogger().logVoiceUpdate(voiceUpdated);
        }
        else if (event instanceof ChannelUpdateSlowmodeEvent slowmodeChanged)
        {
            vortex.getDatabase().tempslowmodes.clearSlowmode(slowmodeChanged.getChannel().getIdLong());
        }
        else if (event instanceof GuildMemberUpdateTimeOutEvent timedOut)
        {
            // Signal the modlogger because someone was timed out
            vortex.getModLogger().setNeedUpdate(timedOut.getGuild());
        }
        else if (event instanceof GuildJoinEvent guildJoined)
        {
            leaveIfNameIsPruned(guildJoined.getGuild());
        }
        else if (event instanceof ReadyEvent)
        {
            ShardInfo si = event.getJDA().getShardInfo();
            LOG.info("Shard "+(si.getShardId()+1)+"/"+si.getShardTotal()+" is ready. Guilds: "+event.getJDA().getGuildCache().size());
        }
    }
    
    private void onMessageReceived(MessageReceivedEvent event)
    {
        if(!event.isFromGuild())
            return;
        Message m = event.getMessage();
        if(m.getAuthor().isBot() || m.isWebhookMessage())
            return;
        
        vortex.getMessageCache().putMessage(m);
        vortex.getAutoMod().performAutomod(m, false);
    }
    
    private void onMessageUpdate(MessageUpdateEvent event)
    {
        if(!event.isFromGuild())
            return;
        Message m = event.getMessage();
        if(m.getAuthor().isBot() || m.isWebhookMessage())
            return;
        
        CachedMessage old = vortex.getMessageCache().putMessage(m);
        if(!isUserEdit(m, old))
            return;
        
        vortex.getAutoMod().performAutomod(m, true);
        // トークンを含む編集は、編集後の本文をメッセージログに書き写さない
        if(!vortex.getAutoMod().containsGuardedToken(m))
            vortex.getBasicLogger().logMessageEdit(m, old);
    }
    
    /**
     * 更新イベントが、利用者による本文や添付の編集かを判定する。
     * 編集でない更新（埋め込みの取り直し、ピン留めなど）でAutoModをやり直すと、過去の発言を今の発言として処罰してしまう。
     */
    private static boolean isUserEdit(Message updated, CachedMessage old)
    {
        if(old != null)
            return !old.getContentRaw().equals(updated.getContentRaw()) 
                    || old.getAttachments().size() != updated.getAttachments().size();
        OffsetDateTime edited = updated.getTimeEdited();
        return edited != null && edited.isAfter(OffsetDateTime.now().minus(RECENT_EDIT_WINDOW));
    }
    
    private void onMessageDelete(MessageDeleteEvent event)
    {
        if(!event.isFromGuild())
            return;
        CachedMessage old = vortex.getMessageCache().pullMessage(event.getGuild(), event.getMessageIdLong());
        vortex.getBasicLogger().logMessageDelete(old);
    }
    
    private void onMessageBulkDelete(MessageBulkDeleteEvent event)
    {
        // Get the messages we had cached
        List<CachedMessage> logged = event.getMessageIds().stream()
                .map(id -> vortex.getMessageCache().pullMessage(event.getGuild(), Long.parseLong(id)))
                .filter(m -> m!=null)
                .collect(Collectors.toList());
        GuildMessageChannel channel = event.getChannel();
        vortex.getBasicLogger().logMessageBulkDelete(logged, event.getMessageIds().size(), channel);
    }
    
    /**
     * 名前が違反しているスレッド（フォーラムの投稿）は、作成者にストライクを与えて削除する。
     */
    private void onThreadCreate(ThreadChannel thread)
    {
        Member owner = thread.getOwner();
        if(owner == null || owner.getUser().isBot())
            return;
        if(!vortex.getAutoMod().punishThreadName(thread, owner))
            return;
        if(thread.getGuild().getSelfMember().hasPermission(thread, Permission.MANAGE_THREADS))
            thread.delete().reason("Automod").queue(success -> {}, failure -> {});
    }
    
    /**
     * 名前が違反する形に変えられたスレッドは、変えた人にストライクを与えて元の名前に戻す
     * （メッセージの溜まったスレッドを丸ごと消さないため、削除はしない）。
     * 誰が変えたかはイベントに入っていないので、監査ログで確かめる。分からなければ何もしない。
     */
    private void onThreadRename(ThreadChannel thread, String oldName)
    {
        Guild guild = thread.getGuild();
        if(!guild.getSelfMember().hasPermission(Permission.VIEW_AUDIT_LOGS))
            return;
        guild.retrieveAuditLogs().type(ActionType.THREAD_UPDATE).limit(RENAME_AUDIT_LOG_ENTRIES).queue(entries -> 
        {
            Member renamer = entries.stream()
                    .filter(entry -> entry.getTargetIdLong() == thread.getIdLong() && entry.getChangeByKey(AuditLogKey.THREAD_NAME) != null)
                    .findFirst()
                    .map(entry -> guild.getMemberById(entry.getUserIdLong()))
                    .orElse(null);
            if(renamer == null || renamer.getUser().isBot())
                return;
            if(!vortex.getAutoMod().punishThreadName(thread, renamer))
                return;
            if(oldName != null && guild.getSelfMember().hasPermission(thread, Permission.MANAGE_THREADS))
                thread.getManager().setName(oldName).reason("Automod").queue(success -> {}, failure -> {});
        }, failure -> {});
    }
    
    private void dehoistInMutualGuilds(List<Guild> guilds, long userId)
    {
        guilds.stream().map(g -> g.getMemberById(userId)).filter(m -> m!=null).forEach(m -> vortex.getAutoMod().dehoist(m));
    }
    
    private void leaveIfNameIsPruned(Guild guild)
    {
        String lower = guild.getName().toLowerCase();
        for(String term: pruneTerms)
            if(lower.contains(term))
            {
                LOG.info("Leaving " + guild + " due to filtered term '" + term + "'");
                guild.leave().queue();
                return;
            }
    }
}
