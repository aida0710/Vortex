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

import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;

/**
 * Botが自動で対処しない、信頼する人の判定。
 * サーバーの所有者と、Botのいちばん上のロールより上のロールを持つ人を信頼する
 * （Discordの仕組みで、Botはその人たちのロールを外せないし、キックもできない）。
 */
public final class TrustedMembers
{
    private TrustedMembers() {}
    
    public static boolean isTrusted(Guild guild, long userId)
    {
        if(guild.getOwnerIdLong() == userId)
            return true;
        Member member = guild.getMemberById(userId);
        return member != null && !guild.getSelfMember().canInteract(member);
    }
}
