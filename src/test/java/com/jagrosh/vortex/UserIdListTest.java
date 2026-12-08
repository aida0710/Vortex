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

import com.jagrosh.vortex.moderation.UserIdList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class UserIdListTest
{
    @Test
    public void mentionsAndRawIdsAreReadInOrder()
    {
        assertEquals(List.of(113156185389092864L, 240254129333731328L, 169463754382114816L),
                List.copyOf(UserIdList.parse("<@113156185389092864> <@!240254129333731328>, 169463754382114816")));
    }
    
    @Test
    public void sameUserIsListedOnce()
    {
        assertEquals(1, UserIdList.parse("<@113156185389092864> 113156185389092864").size());
    }
    
    @Test
    public void textWithoutIdsGivesNothing()
    {
        assertTrue(UserIdList.parse("spamming in general 12345").isEmpty());
    }
}
