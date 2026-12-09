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
package com.jagrosh.vortex.automod;

import com.jagrosh.vortex.utils.FixedCache;
import java.util.Collection;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Invite;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 招待コードがどのサーバーのものかを調べる。
 *
 * @author John Grosh (john.a.grosh@gmail.com)
 */
public class InviteResolver
{
    // 同じ招待コードを繰り返し問い合わせないための控えの数
    private final static int CACHE_SIZE = 5000;
    
    private final Logger log = LoggerFactory.getLogger(InviteResolver.class);
    private final FixedCache<String,ResolvedInvite> cached = new FixedCache<>(CACHE_SIZE);
    
    /**
     * @return 招待先。一時的な失敗（通信エラー、レート制限など）で分からなかったときは {@link ResolvedInvite#UNDETERMINED}
     */
    public synchronized ResolvedInvite resolve(String code, JDA jda)
    {
        if(cached.contains(code))
            return cached.get(code);
        ResolvedInvite resolved = fetch(code, jda);
        // 一時的な失敗は控えない。控えると、通信が戻ったあともその招待コードを判定できなくなる
        if(resolved.state() != ResolvedInvite.State.UNDETERMINED)
            cached.put(code, resolved);
        return resolved;
    }
    
    private ResolvedInvite fetch(String code, JDA jda)
    {
        try
        {
            Invite invite = Invite.resolve(jda, code).complete();
            return ResolvedInvite.toGuild(invite.getGuild() == null ? ResolvedInvite.NO_GUILD : invite.getGuild().getIdLong());
        }
        catch(ErrorResponseException ex)
        {
            if(ex.getErrorResponse() == ErrorResponse.UNKNOWN_INVITE)
                return ResolvedInvite.INVALID;
            log.warn(String.format("Unsuccessful resolving '%s': %s", code, ex.getMeaning()));
            return ResolvedInvite.UNDETERMINED;
        }
        catch(RuntimeException ex)
        {
            log.warn(String.format("Unsuccessful resolving '%s': %s", code, ex));
            return ResolvedInvite.UNDETERMINED;
        }
    }
    
    /**
     * 招待コードを調べた結果。
     *
     * @param state   調べられたか
     * @param guildId 招待先のサーバーのID。サーバー以外（グループDMなど）への招待と、調べられなかったときは {@link #NO_GUILD}
     */
    public record ResolvedInvite(State state, long guildId)
    {
        public enum State
        {
            /** 使える招待 */
            VALID,
            /** 存在しない、または期限切れの招待コード */
            INVALID,
            /** 一時的な失敗（通信エラー、レート制限など）で調べられなかった */
            UNDETERMINED
        }
        
        public final static long NO_GUILD = 0L;
        public final static ResolvedInvite INVALID = new ResolvedInvite(State.INVALID, NO_GUILD);
        public final static ResolvedInvite UNDETERMINED = new ResolvedInvite(State.UNDETERMINED, NO_GUILD);
        
        public static ResolvedInvite toGuild(long guildId)
        {
            return new ResolvedInvite(State.VALID, guildId);
        }
        
        /**
         * @return このサーバー（guildId）でも、許可済みのサーバーでもない所への、使える招待ならtrue
         */
        public boolean isAdvertisementIn(long guildId, Collection<Long> whitelistedGuildIds)
        {
            return state == State.VALID && this.guildId != guildId && !whitelistedGuildIds.contains(this.guildId);
        }
    }
}
