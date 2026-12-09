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
package com.jagrosh.vortex.moderation;

import net.dv8tion.jda.api.Permission;

/**
 * ロックダウンで @everyone から取り上げる権限と、解除のときに戻すための、ロックダウン前の状態。
 *
 * @param allowedBefore ロックダウンする権限のうち、チャンネルの上書きで許可されていたもの（権限のビット）
 * @param deniedBefore  ロックダウンする権限のうち、チャンネルの上書きで拒否されていたもの（権限のビット）
 */
public record LockdownPermissions(long allowedBefore, long deniedBefore)
{
    /** ロックダウン中に @everyone に拒否する権限（発言と、スレッドでの発言・作成） */
    public final static long LOCKED = Permission.getRaw(Permission.MESSAGE_SEND, Permission.MESSAGE_SEND_IN_THREADS, 
            Permission.CREATE_PUBLIC_THREADS, Permission.CREATE_PRIVATE_THREADS, Permission.MESSAGE_ADD_REACTION);
    
    /**
     * @param allowed チャンネルの @everyone の上書きで、今許可されている権限
     * @param denied  チャンネルの @everyone の上書きで、今拒否されている権限
     * @return ロックダウンの前の状態として覚えておく値
     */
    public static LockdownPermissions before(long allowed, long denied)
    {
        return new LockdownPermissions(allowed & LOCKED, denied & LOCKED);
    }
    
    /**
     * @return 元から全部が拒否されていて、ロックダウンしても何も変わらないならtrue
     */
    public boolean wasAlreadyLocked()
    {
        return deniedBefore == LOCKED;
    }
}
