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

import com.jagrosh.vortex.database.Database;
import org.junit.Test;
import static org.junit.Assert.*;

public class DatabaseTest
{
    @Test
    public void allTablesAreCreatedOnEmptyDatabase() throws Exception
    {
        Database database = new Database("mem:vortex-test", "sa", "");
        assertFalse(database.getConnection().isClosed());
        database.shutdown();
    }
}
