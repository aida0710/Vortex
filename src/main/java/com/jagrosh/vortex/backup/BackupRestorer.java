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
package com.jagrosh.vortex.backup;

import com.jagrosh.vortex.backup.ServerBackup.ChannelBackup;
import com.jagrosh.vortex.backup.ServerBackup.OverrideBackup;
import com.jagrosh.vortex.backup.ServerBackup.RoleBackup;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.ChannelType;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.requests.restaction.ChannelAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 控えにあって今のサーバーに無いロールとチャンネルを、作り直す。今あるものは消さないし、変えない。
 * Discordへの要求を1つずつ待つので、呼び出し側は別スレッドで動かす。
 */
public class BackupRestorer
{
    private final static Logger LOG = LoggerFactory.getLogger(BackupRestorer.class);
    
    private final Guild guild;
    private final String auditReason;
    // 控えのときのIDから、作り直した（または今もある）ロールとカテゴリへの対応
    private final Map<Long, Role> rolesByBackupId = new HashMap<>();
    private final Map<Long, Category> categoriesByBackupId = new HashMap<>();
    
    /**
     * @param created 作れたものの名前
     * @param failed  作れなかったものの名前
     */
    public record Result(List<String> created, List<String> failed) {}
    
    public BackupRestorer(Guild guild, String auditReason)
    {
        this.guild = guild;
        this.auditReason = auditReason;
    }
    
    public Result restore(ServerBackup backup, BackupDiff missing)
    {
        List<String> created = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        for(RoleBackup role: missing.roles())
            (createRole(role) ? created : failed).add("@" + role.name());
        for(ChannelBackup channel: missing.channels())
            (createChannel(backup, channel) ? created : failed).add("#" + channel.name());
        return new Result(created, failed);
    }
    
    private boolean createRole(RoleBackup backup)
    {
        try
        {
            // Botは、自分が持っていない権限をロールに付けられない。持っている分だけを付ける
            long grantable = backup.permissions() & Permission.getRaw(guild.getSelfMember().getPermissions());
            Role role = guild.createRole().setName(backup.name()).setColor(backup.color()).setPermissions(grantable)
                    .setHoisted(backup.hoisted()).setMentionable(backup.mentionable()).reason(auditReason).complete();
            rolesByBackupId.put(backup.id(), role);
            return true;
        }
        catch(RuntimeException failure)
        {
            LOG.warn("Could not restore role " + backup.name() + " in " + guild.getId(), failure);
            return false;
        }
    }
    
    private boolean createChannel(ServerBackup backup, ChannelBackup channel)
    {
        try
        {
            ChannelAction<? extends GuildChannel> action = creationOf(channel, parentOf(backup, channel));
            if(action == null)
                return false;
            for(OverrideBackup override: channel.overrides())
                addOverride(backup, action, override);
            GuildChannel created = action.reason(auditReason).complete();
            if(created instanceof Category category)
                categoriesByBackupId.put(channel.id(), category);
            return true;
        }
        catch(RuntimeException failure)
        {
            LOG.warn("Could not restore channel " + channel.name() + " in " + guild.getId(), failure);
            return false;
        }
    }
    
    /**
     * @return そのチャンネルを作る要求。作り直せない種類ならnull
     */
    private ChannelAction<? extends GuildChannel> creationOf(ChannelBackup channel, Category parent)
    {
        ChannelType type;
        try
        {
            type = ChannelType.valueOf(channel.type());
        }
        catch(IllegalArgumentException unknownType)
        {
            return null;
        }
        String topic = channel.topic().isEmpty() ? null : channel.topic();
        return switch(type)
        {
            case CATEGORY -> guild.createCategory(channel.name());
            case TEXT -> guild.createTextChannel(channel.name(), parent).setTopic(topic).setNSFW(channel.nsfw()).setSlowmode(channel.slowmode());
            case NEWS -> guild.createNewsChannel(channel.name(), parent).setTopic(topic).setNSFW(channel.nsfw());
            case FORUM -> guild.createForumChannel(channel.name(), parent).setTopic(topic).setNSFW(channel.nsfw());
            case VOICE -> channel.userLimit() > 0 
                    ? guild.createVoiceChannel(channel.name(), parent).setUserlimit(channel.userLimit()) 
                    : guild.createVoiceChannel(channel.name(), parent);
            case STAGE -> guild.createStageChannel(channel.name(), parent);
            default -> null;
        };
    }
    
    /**
     * @return 入っていたカテゴリ。今もあればそれ、作り直していればそれ、同じ名前のものがあればそれ。どれも無ければnull（カテゴリの外に作る）
     */
    private Category parentOf(ServerBackup backup, ChannelBackup channel)
    {
        if(channel.parentId() == 0)
            return null;
        Category existing = guild.getCategoryById(channel.parentId());
        if(existing != null)
            return existing;
        Category recreated = categoriesByBackupId.get(channel.parentId());
        if(recreated != null)
            return recreated;
        return backup.channels().stream().filter(candidate -> candidate.id() == channel.parentId()).findFirst()
                .flatMap(parent -> guild.getCategoriesByName(parent.name(), false).stream().findFirst())
                .orElse(null);
    }
    
    private void addOverride(ServerBackup backup, ChannelAction<? extends GuildChannel> action, OverrideBackup override)
    {
        // Botは、自分が持っていない権限の上書きを設定できない
        long botPermissions = Permission.getRaw(guild.getSelfMember().getPermissions());
        long allowed = override.allowed() & botPermissions;
        long denied = override.denied() & botPermissions;
        if(!override.isRole())
        {
            if(guild.getMemberById(override.holderId()) != null)
                action.addMemberPermissionOverride(override.holderId(), allowed, denied);
            return;
        }
        Role role = override.holderId() == guild.getIdLong() ? guild.getPublicRole() : guild.getRoleById(override.holderId());
        if(role == null)
            role = rolesByBackupId.get(override.holderId());
        if(role == null)
            role = sameNamedRole(backup, override.holderId());
        if(role != null)
            action.addRolePermissionOverride(role.getIdLong(), allowed, denied);
    }
    
    /**
     * @return 控えのときのIDのロールと同じ名前の、今あるロール（前の復元で作り直したロールは、IDが変わっている）。無ければnull
     */
    private Role sameNamedRole(ServerBackup backup, long backupRoleId)
    {
        return backup.roles().stream().filter(role -> role.id() == backupRoleId).findFirst()
                .flatMap(role -> guild.getRolesByName(role.name(), false).stream().findFirst())
                .orElse(null);
    }
}
