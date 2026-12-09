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

import com.jagrosh.vortex.database.managers.ProtectionManager.ProtectionSettings;
import java.time.Duration;

/**
 * 参加したアカウントを、サーバーの基準（アカウントの古さ、アイコンの有無）で通すかどうかの判定。
 */
public final class JoinGate
{
    public enum Rejection
    {
        /** アカウントが、決めた時間より新しい */
        NEW_ACCOUNT("newAccount"),
        /** アイコンを設定していない */
        NO_AVATAR("noAvatar");
        
        /** 文言のキー（joingate.reason.&lt;key&gt;、dm.joingate.&lt;key&gt;）に使う名前 */
        public final String key;
        
        Rejection(String key)
        {
            this.key = key;
        }
    }
    
    private JoinGate() {}
    
    /**
     * @return 参加を認めない理由。認めるならnull
     */
    public static Rejection rejectionOf(Duration accountAge, boolean hasAvatar, ProtectionSettings settings)
    {
        if(settings.minAccountAgeHours() > 0 && accountAge.compareTo(Duration.ofHours(settings.minAccountAgeHours())) < 0)
            return Rejection.NEW_ACCOUNT;
        if(settings.requireAvatar() && !hasAvatar)
            return Rejection.NO_AVATAR;
        return null;
    }
}
