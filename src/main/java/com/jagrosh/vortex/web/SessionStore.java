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
package com.jagrosh.vortex.web;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ログイン中の利用者のセッション。メモリに持つので、Botを再起動すると全員ログインし直しになる。
 */
public class SessionStore
{
    public final static Duration SESSION_LIFETIME = Duration.ofDays(7);
    // セッションIDのバイト数。推測できない長さ（256ビット）
    private final static int SESSION_ID_BYTES = 32;
    
    private final SecureRandom random = new SecureRandom();
    private final Map<String,Session> sessions = new ConcurrentHashMap<>();
    
    /**
     * @param avatarUrl アバター画像のURL
     */
    public record User(long id, String name, String avatarUrl) {}
    
    private record Session(User user, Instant expiresAt) {}
    
    /**
     * @return 新しいセッションのID。Cookieに入れてブラウザへ渡す
     */
    public String create(User user)
    {
        removeExpired();
        String sessionId = randomToken();
        sessions.put(sessionId, new Session(user, Instant.now().plus(SESSION_LIFETIME)));
        return sessionId;
    }
    
    /**
     * @return そのセッションの利用者。セッションが無い・期限切れならnull
     */
    public User find(String sessionId)
    {
        if(sessionId == null)
            return null;
        Session session = sessions.get(sessionId);
        if(session == null)
            return null;
        if(session.expiresAt().isBefore(Instant.now()))
        {
            sessions.remove(sessionId);
            return null;
        }
        return session.user();
    }
    
    public void remove(String sessionId)
    {
        if(sessionId != null)
            sessions.remove(sessionId);
    }
    
    public String randomToken()
    {
        byte[] bytes = new byte[SESSION_ID_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    
    private void removeExpired()
    {
        Instant now = Instant.now();
        sessions.values().removeIf(session -> session.expiresAt().isBefore(now));
    }
}
