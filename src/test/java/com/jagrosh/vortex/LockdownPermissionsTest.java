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
package com.jagrosh.vortex;

import com.jagrosh.vortex.moderation.LockdownPermissions;
import net.dv8tion.jda.api.Permission;
import org.junit.Test;
import static org.junit.Assert.*;

public class LockdownPermissionsTest
{
    @Test
    public void onlyTheLockedPermissionsAreRemembered()
    {
        long allowed = Permission.getRaw(Permission.MESSAGE_SEND, Permission.VIEW_CHANNEL);
        long denied = Permission.getRaw(Permission.MESSAGE_ADD_REACTION, Permission.MESSAGE_ATTACH_FILES);
        LockdownPermissions before = LockdownPermissions.before(allowed, denied);
        assertEquals(Permission.MESSAGE_SEND.getRawValue(), before.allowedBefore());
        assertEquals(Permission.MESSAGE_ADD_REACTION.getRawValue(), before.deniedBefore());
        assertFalse(before.wasAlreadyLocked());
    }
    
    @Test
    public void aChannelWhereEverythingIsAlreadyDeniedCountsAsLocked()
    {
        assertTrue(LockdownPermissions.before(0, LockdownPermissions.LOCKED | Permission.VIEW_CHANNEL.getRawValue()).wasAlreadyLocked());
        assertFalse(LockdownPermissions.before(0, 0).wasAlreadyLocked());
    }
}
