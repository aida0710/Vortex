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
package com.jagrosh.vortex;

import com.jagrosh.vortex.automod.InviteResolver.ResolvedInvite;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ResolvedInviteTest
{
    private final static long THIS_GUILD = 100L;
    private final static long WHITELISTED_GUILD = 200L;
    private final static long OTHER_GUILD = 300L;
    private final static List<Long> WHITELIST = List.of(WHITELISTED_GUILD);
    
    @Test
    public void inviteToAnotherGuildIsAdvertisement()
    {
        assertTrue(ResolvedInvite.toGuild(OTHER_GUILD).isAdvertisementIn(THIS_GUILD, WHITELIST));
    }
    
    @Test
    public void inviteToThisGuildIsNotAdvertisement()
    {
        assertFalse(ResolvedInvite.toGuild(THIS_GUILD).isAdvertisementIn(THIS_GUILD, WHITELIST));
    }
    
    @Test
    public void inviteToWhitelistedGuildIsNotAdvertisement()
    {
        assertFalse(ResolvedInvite.toGuild(WHITELISTED_GUILD).isAdvertisementIn(THIS_GUILD, WHITELIST));
    }
    
    @Test
    public void inviteThatCouldNotBeResolvedIsNotAdvertisement()
    {
        assertFalse(ResolvedInvite.UNDETERMINED.isAdvertisementIn(THIS_GUILD, WHITELIST));
        assertFalse(ResolvedInvite.INVALID.isAdvertisementIn(THIS_GUILD, WHITELIST));
    }
    
    @Test
    public void invalidAndUndeterminedAreDistinct()
    {
        assertNotEquals(ResolvedInvite.INVALID, ResolvedInvite.UNDETERMINED);
    }
    
    @Test
    public void inviteToGroupDmIsAdvertisement()
    {
        assertTrue(ResolvedInvite.toGuild(ResolvedInvite.NO_GUILD).isAdvertisementIn(THIS_GUILD, WHITELIST));
    }
}
