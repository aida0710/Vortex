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
package com.jagrosh.vortex.commands;

import com.jagrosh.vortex.Vortex;
import java.util.Arrays;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;

/**
 * コマンドを使える人の判定。スラッシュコマンドとWebの設定画面で同じ判定を使う。
 */
public class CommandAccess
{
    /**
     * モデレーション用のコマンドを使えるか。モデレーターロールを持っているか、必要な権限をすべて持っていれば使える。
     *
     * @param channel コマンドを使ったチャンネル。メッセージ関係の権限はこのチャンネルでの権限を見る
     */
    public static boolean isModerator(Vortex vortex, Member member, GuildChannel channel, Permission... requiredPermissions)
    {
        Role moderatorRole = vortex.getDatabase().settings.getSettings(member.getGuild()).getModeratorRole(member.getGuild());
        if(moderatorRole != null && member.getRoles().contains(moderatorRole))
            return true;
        return Arrays.stream(requiredPermissions)
                .allMatch(permission -> permission.isChannel() ? member.hasPermission(channel, permission) : member.hasPermission(permission));
    }
    
    public static String listPermissions(Permission... permissions)
    {
        return Arrays.stream(permissions).map(Permission::getName).collect(Collectors.joining(", "));
    }
}
