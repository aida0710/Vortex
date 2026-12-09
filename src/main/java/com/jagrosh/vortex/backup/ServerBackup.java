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
package com.jagrosh.vortex.backup;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * サーバーのロールとチャンネルの構成の控え。メッセージ、メンバーへのロールの割り当て、絵文字は含まない。
 *
 * @param createdEpochSeconds 控えを作った時刻
 */
public record ServerBackup(long createdEpochSeconds, List<RoleBackup> roles, List<ChannelBackup> channels)
{
    /**
     * @param permissions 権限のビット
     * @param position    並び順（大きいほど上）
     */
    public record RoleBackup(long id, String name, int color, long permissions, boolean hoisted, boolean mentionable, int position) {}
    
    /**
     * チャンネルの、ロールかメンバーごとの権限の上書き。
     */
    public record OverrideBackup(long holderId, boolean isRole, long allowed, long denied) {}
    
    /**
     * @param type      チャンネルの種類（ChannelType の名前）
     * @param parentId  入っているカテゴリのID。カテゴリに入っていなければ0
     * @param topic     トピック。無ければ空文字
     * @param slowmode  低速モードの秒数
     * @param bitrate   ボイスチャンネルのビットレート。ボイスでなければ0
     * @param userLimit ボイスチャンネルの人数の上限。無制限かボイスでなければ0
     */
    public record ChannelBackup(long id, String name, String type, long parentId, int position, String topic, boolean nsfw, 
            int slowmode, int bitrate, int userLimit, List<OverrideBackup> overrides) {}
    
    public JSONObject toJson()
    {
        JSONArray rolesJson = new JSONArray();
        for(RoleBackup role: roles)
            rolesJson.put(new JSONObject().put("id", role.id()).put("name", role.name()).put("color", role.color())
                    .put("permissions", role.permissions()).put("hoisted", role.hoisted()).put("mentionable", role.mentionable())
                    .put("position", role.position()));
        JSONArray channelsJson = new JSONArray();
        for(ChannelBackup channel: channels)
        {
            JSONArray overridesJson = new JSONArray();
            for(OverrideBackup override: channel.overrides())
                overridesJson.put(new JSONObject().put("holderId", override.holderId()).put("isRole", override.isRole())
                        .put("allowed", override.allowed()).put("denied", override.denied()));
            channelsJson.put(new JSONObject().put("id", channel.id()).put("name", channel.name()).put("type", channel.type())
                    .put("parentId", channel.parentId()).put("position", channel.position()).put("topic", channel.topic())
                    .put("nsfw", channel.nsfw()).put("slowmode", channel.slowmode()).put("bitrate", channel.bitrate())
                    .put("userLimit", channel.userLimit()).put("overrides", overridesJson));
        }
        return new JSONObject().put("createdEpochSeconds", createdEpochSeconds).put("roles", rolesJson).put("channels", channelsJson);
    }
    
    public static ServerBackup fromJson(JSONObject json)
    {
        List<RoleBackup> roles = new ArrayList<>();
        JSONArray rolesJson = json.getJSONArray("roles");
        for(int i = 0; i < rolesJson.length(); i++)
        {
            JSONObject role = rolesJson.getJSONObject(i);
            roles.add(new RoleBackup(role.getLong("id"), role.getString("name"), role.getInt("color"), role.getLong("permissions"), 
                    role.getBoolean("hoisted"), role.getBoolean("mentionable"), role.getInt("position")));
        }
        List<ChannelBackup> channels = new ArrayList<>();
        JSONArray channelsJson = json.getJSONArray("channels");
        for(int i = 0; i < channelsJson.length(); i++)
        {
            JSONObject channel = channelsJson.getJSONObject(i);
            List<OverrideBackup> overrides = new ArrayList<>();
            JSONArray overridesJson = channel.getJSONArray("overrides");
            for(int j = 0; j < overridesJson.length(); j++)
            {
                JSONObject override = overridesJson.getJSONObject(j);
                overrides.add(new OverrideBackup(override.getLong("holderId"), override.getBoolean("isRole"), 
                        override.getLong("allowed"), override.getLong("denied")));
            }
            channels.add(new ChannelBackup(channel.getLong("id"), channel.getString("name"), channel.getString("type"), 
                    channel.getLong("parentId"), channel.getInt("position"), channel.getString("topic"), channel.getBoolean("nsfw"), 
                    channel.getInt("slowmode"), channel.getInt("bitrate"), channel.getInt("userLimit"), overrides));
        }
        return new ServerBackup(json.getLong("createdEpochSeconds"), roles, channels);
    }
}
