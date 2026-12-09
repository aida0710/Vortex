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

import com.jagrosh.vortex.backup.BackupDiff.Existing;
import com.jagrosh.vortex.backup.ServerBackup.ChannelBackup;
import com.jagrosh.vortex.backup.ServerBackup.OverrideBackup;
import com.jagrosh.vortex.backup.ServerBackup.RoleBackup;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.attribute.IAgeRestrictedChannel;
import net.dv8tion.jda.api.entities.channel.attribute.ICategorizableChannel;
import net.dv8tion.jda.api.entities.channel.attribute.IPermissionContainer;
import net.dv8tion.jda.api.entities.channel.attribute.IPositionableChannel;
import net.dv8tion.jda.api.entities.channel.attribute.ISlowmodeChannel;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.entities.channel.middleman.StandardGuildMessageChannel;

/**
 * 今のサーバーのロールとチャンネルの構成を読み取る。
 */
public final class ServerSnapshot
{
    private ServerSnapshot() {}
    
    public static ServerBackup of(Guild guild)
    {
        return new ServerBackup(Instant.now().getEpochSecond(), 
                restorableRoles(guild).stream().map(ServerSnapshot::backupOf).toList(), 
                guild.getChannels().stream().map(ServerSnapshot::backupOf).toList());
    }
    
    public static Set<Existing> existingRoles(Guild guild)
    {
        return guild.getRoles().stream().map(role -> new Existing(role.getIdLong(), role.getName(), "")).collect(Collectors.toSet());
    }
    
    public static Set<Existing> existingChannels(Guild guild)
    {
        return guild.getChannels().stream()
                .map(channel -> new Existing(channel.getIdLong(), channel.getName(), channel.getType().name()))
                .collect(Collectors.toSet());
    }
    
    /**
     * @return 作り直せるロール。@everyone と、Botや連携が持つロール（Discordが管理していて、作れない）は除く
     */
    private static List<Role> restorableRoles(Guild guild)
    {
        return guild.getRoles().stream().filter(role -> !role.isPublicRole() && !role.isManaged()).toList();
    }
    
    private static RoleBackup backupOf(Role role)
    {
        return new RoleBackup(role.getIdLong(), role.getName(), role.getColors().getPrimaryRaw(), role.getPermissionsRaw(), 
                role.isHoisted(), role.isMentionable(), role.getPosition());
    }
    
    private static ChannelBackup backupOf(GuildChannel channel)
    {
        long parentId = channel instanceof ICategorizableChannel categorizable ? categorizable.getParentCategoryIdLong() : 0L;
        int position = channel instanceof IPositionableChannel positionable ? positionable.getPositionRaw() : 0;
        String topic = channel instanceof StandardGuildMessageChannel messageChannel && messageChannel.getTopic() != null ? messageChannel.getTopic() : "";
        boolean nsfw = channel instanceof IAgeRestrictedChannel ageRestricted && ageRestricted.isNSFW();
        int slowmode = channel instanceof ISlowmodeChannel slowmodeChannel ? slowmodeChannel.getSlowmode() : 0;
        int bitrate = channel instanceof AudioChannel audio ? audio.getBitrate() : 0;
        int userLimit = channel instanceof VoiceChannel voice ? voice.getUserLimit() : 0;
        List<OverrideBackup> overrides = channel instanceof IPermissionContainer container 
                ? container.getPermissionOverrides().stream()
                        .map(override -> new OverrideBackup(override.getIdLong(), override.isRoleOverride(), override.getAllowedRaw(), override.getDeniedRaw()))
                        .toList() 
                : List.of();
        return new ChannelBackup(channel.getIdLong(), channel.getName(), channel.getType().name(), parentId, position, topic, nsfw, 
                slowmode, bitrate, userLimit, overrides);
    }
}
