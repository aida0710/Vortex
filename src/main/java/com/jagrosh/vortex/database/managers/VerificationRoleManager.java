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
package com.jagrosh.vortex.database.managers;

import com.jagrosh.easysql.DataManager;
import com.jagrosh.easysql.DatabaseConnector;
import com.jagrosh.easysql.SQLColumn;
import com.jagrosh.easysql.columns.LongColumn;
import net.dv8tion.jda.api.entities.Guild;

/**
 * 認証に通った人に付けるロールの読み書き。ロールが設定されていないサーバーでは、認証は無効。
 */
public class VerificationRoleManager extends DataManager
{
    public final static SQLColumn<Long> GUILD_ID = new LongColumn("GUILD_ID", false, 0L, true);
    public final static SQLColumn<Long> ROLE_ID = new LongColumn("ROLE_ID", false, 0L);
    
    public VerificationRoleManager(DatabaseConnector connector)
    {
        super(connector, "VERIFICATION_ROLES");
    }
    
    /**
     * @return 認証に通った人に付けるロールのID。設定されていなければ0
     */
    public long getRoleId(Guild guild)
    {
        Long roleId = read(selectAll(GUILD_ID.is(guild.getIdLong())), rs -> rs.next() ? ROLE_ID.getValue(rs) : 0L);
        return roleId == null ? 0L : roleId;
    }
    
    /**
     * @param roleId 0なら、認証を無効にする
     */
    public void setRoleId(Guild guild, long roleId)
    {
        readWrite(selectAll(GUILD_ID.is(guild.getIdLong())), rs -> 
        {
            boolean exists = rs.next();
            if(roleId == 0)
            {
                if(exists)
                    rs.deleteRow();
                return;
            }
            if(!exists)
            {
                rs.moveToInsertRow();
                GUILD_ID.updateValue(rs, guild.getIdLong());
            }
            ROLE_ID.updateValue(rs, roleId);
            if(exists)
                rs.updateRow();
            else
                rs.insertRow();
        });
    }
}
