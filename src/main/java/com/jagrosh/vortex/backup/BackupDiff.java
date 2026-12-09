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
import com.jagrosh.vortex.backup.ServerBackup.RoleBackup;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * 控えにあって、今のサーバーに無いロールとチャンネル。復元は、これだけを作る（今あるものは消さないし、変えない）。
 *
 * @param roles    作るロール。下にあったものから順
 * @param channels 作るチャンネル。カテゴリが先で、その中は上にあったものから順
 */
public record BackupDiff(List<RoleBackup> roles, List<ChannelBackup> channels)
{
    private final static String CATEGORY_TYPE = "CATEGORY";
    
    /**
     * 今のサーバーにあるロール1つ、またはチャンネル1つ。
     *
     * @param type チャンネルの種類。ロールでは空文字
     */
    public record Existing(long id, String name, String type) {}
    
    /**
     * 同じIDのものがあれば「ある」とみなす。IDが違っても、名前（チャンネルは種類も）が同じものがあれば「ある」とみなす。
     * 一度復元したものはIDが変わるので、名前でも見ないと、同じ控えからもう一度復元したときに二重に作ってしまう。
     */
    public static BackupDiff missingFrom(ServerBackup backup, Set<Existing> existingRoles, Set<Existing> existingChannels)
    {
        List<RoleBackup> roles = backup.roles().stream()
                .filter(role -> existingRoles.stream().noneMatch(existing -> existing.id() == role.id() || existing.name().equals(role.name())))
                .sorted(Comparator.comparingInt(RoleBackup::position))
                .toList();
        List<ChannelBackup> channels = backup.channels().stream()
                .filter(channel -> existingChannels.stream().noneMatch(existing -> existing.id() == channel.id() 
                        || (existing.name().equals(channel.name()) && existing.type().equals(channel.type()))))
                .sorted(Comparator.comparing((ChannelBackup channel) -> !channel.type().equals(CATEGORY_TYPE))
                        .thenComparingInt(ChannelBackup::position))
                .toList();
        return new BackupDiff(roles, channels);
    }
    
    public boolean isEmpty()
    {
        return roles.isEmpty() && channels.isEmpty();
    }
}
