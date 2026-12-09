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
package com.jagrosh.vortex.web;

import com.jagrosh.vortex.web.SessionStore.User;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.json.JSONObject;

/**
 * Discordログイン（OAuth2の認可コードフロー）。取得するのは利用者の識別情報（identify）だけ。
 * 利用者がどのサーバーを管理できるかは、Botが持っているメンバーの情報で確かめるので、参加サーバーの一覧は取得しない。
 */
public class DiscordOAuth
{
    private final static String AUTHORIZE_URL = "https://discord.com/oauth2/authorize";
    private final static String API_BASE = "https://discord.com/api/v10";
    private final static String SCOPE = "identify";
    private final static Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    
    private final WebConfig config;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(REQUEST_TIMEOUT).build();
    
    public DiscordOAuth(WebConfig config)
    {
        this.config = config;
    }
    
    /**
     * @param state ログインを始めたブラウザを戻り先で確かめるための、推測できない値
     * @return 利用者を送るDiscordの認可画面のURL
     */
    public String authorizeUrl(String state)
    {
        return AUTHORIZE_URL + "?response_type=code&client_id=" + encode(config.clientId()) + "&scope=" + SCOPE
                + "&redirect_uri=" + encode(config.redirectUri()) + "&state=" + encode(state) + "&prompt=none";
    }
    
    /**
     * @param code Discordが戻り先に付けた認可コード
     * @return ログインした利用者
     * @throws IOException Discordとの通信に失敗した、またはコードが無効だった
     */
    public User fetchUser(String code) throws IOException, InterruptedException
    {
        String form = "grant_type=authorization_code&code=" + encode(code) + "&redirect_uri=" + encode(config.redirectUri())
                + "&client_id=" + encode(config.clientId()) + "&client_secret=" + encode(config.clientSecret());
        JSONObject token = send(HttpRequest.newBuilder(URI.create(API_BASE + "/oauth2/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
        JSONObject user = send(HttpRequest.newBuilder(URI.create(API_BASE + "/users/@me"))
                .header("Authorization", "Bearer " + token.getString("access_token"))
                .GET());
        long id = Long.parseUnsignedLong(user.getString("id"));
        String avatarHash = user.optString("avatar", null);
        String avatarUrl = avatarHash == null 
                ? "https://cdn.discordapp.com/embed/avatars/" + ((id >> 22) % 6) + ".png"
                : "https://cdn.discordapp.com/avatars/" + id + "/" + avatarHash + ".png?size=64";
        String name = user.isNull("global_name") ? user.getString("username") : user.getString("global_name");
        return new User(id, name, avatarUrl);
    }
    
    private JSONObject send(HttpRequest.Builder request) throws IOException, InterruptedException
    {
        HttpResponse<String> response = http.send(request.timeout(REQUEST_TIMEOUT).build(), HttpResponse.BodyHandlers.ofString());
        if(response.statusCode() != 200)
            throw new IOException("Discord returned HTTP " + response.statusCode());
        return new JSONObject(response.body());
    }
    
    private static String encode(String value)
    {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
