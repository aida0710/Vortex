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
import com.jagrosh.easysql.columns.StringColumn;
import java.util.ArrayList;
import java.util.List;

/**
 * 認証に通った人の記録（サブアカウントを見つけるための、IPアドレスと端末の印のハッシュ）の読み書き。
 * 生のIPアドレスは持たない。記録は、決めた日数が過ぎたら消す。
 */
public class VerificationRecordManager extends DataManager
{
    // HMAC-SHA256を16進で書いた長さ
    private final static int HASH_LENGTH = 64;
    private final static String HASH_FORMAT = "[0-9a-f]{" + HASH_LENGTH + "}";
    
    public final static SQLColumn<Long> GUILD_ID = new LongColumn("GUILD_ID", false, 0L);
    public final static SQLColumn<Long> USER_ID = new LongColumn("USER_ID", false, 0L);
    public final static SQLColumn<String> ADDRESS_HASH = new StringColumn("ADDRESS_HASH", true, null, HASH_LENGTH);
    public final static SQLColumn<String> DEVICE_HASH = new StringColumn("DEVICE_HASH", true, null, HASH_LENGTH);
    public final static SQLColumn<Long> VERIFIED_AT = new LongColumn("VERIFIED_AT", false, 0L);
    
    public VerificationRecordManager(DatabaseConnector connector)
    {
        super(connector, "VERIFICATIONS");
    }

    @Override
    protected String primaryKey()
    {
        return GUILD_ID + ", " + USER_ID;
    }
    
    /**
     * @param addressHash IPアドレスのハッシュ。アドレスを記録しないとき（インターネットのアドレスでないとき）はnull
     */
    public void save(long guildId, long userId, String addressHash, String deviceHash, long verifiedAtEpochSeconds)
    {
        readWrite(selectAll(GUILD_ID.is(guildId) + " AND " + USER_ID.is(userId)), rs -> 
        {
            boolean exists = rs.next();
            if(!exists)
            {
                rs.moveToInsertRow();
                GUILD_ID.updateValue(rs, guildId);
                USER_ID.updateValue(rs, userId);
            }
            ADDRESS_HASH.updateValue(rs, addressHash);
            DEVICE_HASH.updateValue(rs, deviceHash);
            VERIFIED_AT.updateValue(rs, verifiedAtEpochSeconds);
            if(exists)
                rs.updateRow();
            else
                rs.insertRow();
        });
    }
    
    /**
     * @return 同じIPアドレスのハッシュで認証した、ほかの人のID
     */
    public List<Long> otherUsersWithAddress(long guildId, long userId, String addressHash)
    {
        return otherUsersWith(guildId, userId, ADDRESS_HASH, addressHash);
    }
    
    /**
     * @return 同じ端末の印のハッシュで認証した、ほかの人のID
     */
    public List<Long> otherUsersWithDevice(long guildId, long userId, String deviceHash)
    {
        return otherUsersWith(guildId, userId, DEVICE_HASH, deviceHash);
    }
    
    private List<Long> otherUsersWith(long guildId, long userId, SQLColumn<String> column, String hash)
    {
        // 条件の文に埋め込むので、ハッシュの形（16進）であることを確かめる
        if(hash == null || !hash.matches(HASH_FORMAT))
            return List.of();
        List<Long> found = read(selectAll(GUILD_ID.is(guildId) + " AND " + column + " = '" + hash + "'"), rs -> 
        {
            List<Long> users = new ArrayList<>();
            while(rs.next())
                if(USER_ID.getValue(rs) != userId)
                    users.add(USER_ID.getValue(rs));
            return users;
        });
        return found == null ? List.of() : found;
    }
    
    public void deleteOlderThan(long epochSeconds)
    {
        readWrite(selectAll(VERIFIED_AT + " < " + epochSeconds), rs -> 
        {
            while(rs.next())
                rs.deleteRow();
        });
    }
}
