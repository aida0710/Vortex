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

import com.jagrosh.vortex.automod.JoinGate;
import com.jagrosh.vortex.automod.JoinGate.Rejection;
import com.jagrosh.vortex.database.managers.ProtectionManager.ProtectionSettings;
import java.time.Duration;
import org.junit.Test;
import static org.junit.Assert.*;

public class JoinGateTest
{
    @Test
    public void nothingIsRejectedWhenTheGateIsOff()
    {
        ProtectionSettings off = new ProtectionSettings(0, false, 0L, 0, 0);
        assertNull(JoinGate.rejectionOf(Duration.ofMinutes(1), false, off));
    }
    
    @Test
    public void accountsYoungerThanTheMinimumAreRejected()
    {
        ProtectionSettings oneDay = new ProtectionSettings(24, false, 0L, 0, 0);
        assertEquals(Rejection.NEW_ACCOUNT, JoinGate.rejectionOf(Duration.ofHours(23), true, oneDay));
        assertNull(JoinGate.rejectionOf(Duration.ofHours(24), true, oneDay));
        assertNull(JoinGate.rejectionOf(Duration.ofDays(400), false, oneDay));
    }
    
    @Test
    public void accountsWithoutAnAvatarAreRejectedWhenRequired()
    {
        ProtectionSettings avatarRequired = new ProtectionSettings(0, true, 0L, 0, 0);
        assertEquals(Rejection.NO_AVATAR, JoinGate.rejectionOf(Duration.ofDays(400), false, avatarRequired));
        assertNull(JoinGate.rejectionOf(Duration.ofMinutes(1), true, avatarRequired));
    }
}
