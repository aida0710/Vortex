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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jagrosh.vortex.config.AutomodConfig;
import com.jagrosh.vortex.config.GuildConfigService.FilterDefinition;
import com.jagrosh.vortex.web.GuildConfigApi.GeneralConfig;
import com.jagrosh.vortex.web.GuildConfigApi.IgnoreConfig;
import com.jagrosh.vortex.web.GuildConfigApi.PunishmentConfig;
import java.util.Iterator;
import java.util.Set;
import java.util.TreeSet;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * 設定画面（web/src/api/types.ts）とやり取りするJSONの形。項目の名前が画面の型とずれると保存できなくなる。
 */
public class WebJsonTest
{
    private final ObjectMapper mapper = new ObjectMapper();
    
    @Test
    public void automodConfigUsesTheFieldNamesOfTheWebPage() throws Exception
    {
        String json = "{\"inviteStrikes\":2,\"referralStrikes\":3,\"copypastaStrikes\":1,\"everyoneStrikes\":0,\"maxLines\":10,"
                + "\"maxMentions\":10,\"maxRoleMentions\":4,\"duplicateStrikes\":1,\"duplicateDeleteThreshold\":2,"
                + "\"duplicateStrikeThreshold\":4,\"dehoistCharacter\":\"!\",\"raidJoins\":10,\"raidSeconds\":10,\"resolveLinks\":false}";
        AutomodConfig config = mapper.readValue(json, AutomodConfig.class);
        assertEquals(new AutomodConfig(2, 3, 1, 0, 10, 10, 4, 1, 2, 4, "!", 10, 10, false), config);
        assertEquals(fieldNames(mapper.readTree(json)), fieldNames(mapper.valueToTree(config)));
    }
    
    @Test
    public void generalConfigIsReadFromTheWebPage() throws Exception
    {
        GeneralConfig general = mapper.readValue("{\"moderatorRoleId\":\"22\",\"mutedRoleId\":null,\"timezone\":\"Asia/Tokyo\","
                + "\"logChannels\":{\"mod\":\"12\",\"message\":\"13\"}}", GeneralConfig.class);
        assertEquals("22", general.moderatorRoleId());
        assertNull(general.mutedRoleId());
        assertEquals("Asia/Tokyo", general.timezone());
        assertNull(general.botLanguage());
        assertEquals("12", general.logChannels().get("mod"));
    }
    
    @Test
    public void listsAreReadFromTheWebPage() throws Exception
    {
        PunishmentConfig[] punishments = mapper.readValue("[{\"strikes\":2,\"action\":\"MUTE\",\"minutes\":10}]", PunishmentConfig[].class);
        assertEquals(new PunishmentConfig(2, "MUTE", 10), punishments[0]);
        FilterDefinition[] filters = mapper.readValue("[{\"name\":\"暴言\",\"strikes\":1,\"content\":\"ばか*\"}]", FilterDefinition[].class);
        assertEquals(new FilterDefinition("暴言", 1, "ばか*"), filters[0]);
        IgnoreConfig ignores = mapper.readValue("{\"roleIds\":[\"24\"],\"channelIds\":[\"14\"]}", IgnoreConfig.class);
        assertEquals("24", ignores.roleIds().get(0));
        assertEquals("14", ignores.channelIds().get(0));
    }
    
    private static Set<String> fieldNames(JsonNode node)
    {
        Set<String> names = new TreeSet<>();
        for(Iterator<String> iterator = node.fieldNames(); iterator.hasNext(); )
            names.add(iterator.next());
        return names;
    }
}
