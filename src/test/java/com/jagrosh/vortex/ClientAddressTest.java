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

import com.jagrosh.vortex.verification.ClientAddress;
import com.jagrosh.vortex.verification.VerificationHasher;
import org.junit.Test;
import static org.junit.Assert.*;

public class ClientAddressTest
{
    @Test
    public void theForwardedHeaderIsIgnoredWithoutATrustedProxy()
    {
        assertEquals("203.0.113.9", ClientAddress.of("203.0.113.9", "198.51.100.1", 0));
        assertEquals("203.0.113.9", ClientAddress.of("203.0.113.9", null, 1));
    }
    
    @Test
    public void onlyTheHopsWrittenByTrustedProxiesAreBelieved()
    {
        // 利用者が自分で書いた先頭の値（1.2.3.4）は信じない
        assertEquals("198.51.100.7", ClientAddress.of("127.0.0.1", "1.2.3.4, 198.51.100.7", 1));
        assertEquals("198.51.100.7", ClientAddress.of("127.0.0.1", "1.2.3.4, 198.51.100.7, 203.0.113.5", 2));
        assertEquals("127.0.0.1", ClientAddress.of("127.0.0.1", "198.51.100.7", 2));
    }
    
    @Test
    public void addressesThatAreNotOnTheInternetAreNotCompared()
    {
        assertNull(ClientAddress.comparable("127.0.0.1"));
        assertNull(ClientAddress.comparable("10.1.2.3"));
        assertNull(ClientAddress.comparable("192.168.0.5"));
        assertNull(ClientAddress.comparable("172.17.0.1"));
        assertNull(ClientAddress.comparable("::1"));
        assertNull(ClientAddress.comparable("fd12:3456::1"));
        assertNull(ClientAddress.comparable("example.com"));
        assertNull(ClientAddress.comparable(null));
    }
    
    @Test
    public void ipv6AddressesOnTheSameLineCompareEqual()
    {
        assertEquals("198.51.100.7", ClientAddress.comparable("198.51.100.7"));
        assertEquals(ClientAddress.comparable("2001:db8:1:2:aaaa::1"), ClientAddress.comparable("2001:db8:1:2:bbbb::2"));
        assertNotEquals(ClientAddress.comparable("2001:db8:1:2::1"), ClientAddress.comparable("2001:db8:1:3::1"));
    }
    
    @Test
    public void hashesDependOnTheKeyTheGuildAndTheKind()
    {
        VerificationHasher hasher = new VerificationHasher(new byte[]{1, 2, 3});
        String hash = hasher.hash(1L, "address", "198.51.100.7");
        assertEquals(hash, hasher.hash(1L, "address", "198.51.100.7"));
        assertNotEquals(hash, hasher.hash(2L, "address", "198.51.100.7"));
        assertNotEquals(hash, hasher.hash(1L, "device", "198.51.100.7"));
        assertNotEquals(hash, new VerificationHasher(new byte[]{9}).hash(1L, "address", "198.51.100.7"));
        assertFalse(hash.contains("198.51.100.7"));
    }
}
