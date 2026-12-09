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
package com.jagrosh.vortex.web;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.verification.ClientAddress;
import com.jagrosh.vortex.verification.VerificationService;
import com.jagrosh.vortex.verification.VerificationService.Outcome;
import com.jagrosh.vortex.web.SessionStore.User;
import io.javalin.http.Context;
import io.javalin.http.NotFoundResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.dv8tion.jda.api.entities.Guild;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 認証ページのための、ログインの要らない口。設定画面のログイン（7日のセッション）は作らない。
 */
public class VerificationRoutes
{
    private final static Logger LOG = LoggerFactory.getLogger(VerificationRoutes.class);
    /** OAuthの state の先頭に付けて、戻ってきたときに「設定画面のログイン」と区別する */
    public final static String STATE_PREFIX = "verify:";
    private final static String FORWARDED_FOR_HEADER = "X-Forwarded-For";
    // 同じブラウザで別のアカウントが認証していないかを見るための印。ブラウザに1年覚えさせる
    private final static String DEVICE_COOKIE = "vortex_device";
    private final static int DEVICE_COOKIE_SECONDS = 365 * 24 * 60 * 60;
    
    private final Vortex vortex;
    private final WebConfig config;
    private final DiscordOAuth oauth;
    private final Supplier<String> randomToken;
    
    public VerificationRoutes(Vortex vortex, WebConfig config, DiscordOAuth oauth, Supplier<String> randomToken)
    {
        this.vortex = vortex;
        this.config = config;
        this.oauth = oauth;
        this.randomToken = randomToken;
    }
    
    /**
     * 認証ページに出す、サーバーの名前とアイコン。認証が無効のサーバーは、無いものとして答える
     * （ログインしていない人が、IDからサーバーの名前を調べられないようにする）。
     */
    public void info(Context context)
    {
        Guild guild = guildWithVerification(context.pathParam("guildId"));
        Map<String,Object> info = new LinkedHashMap<>();
        info.put("guildName", guild.getName());
        info.put("iconUrl", guild.getIconUrl());
        info.put("retentionDays", VerificationService.RECORD_RETENTION.toDays());
        context.json(info);
    }
    
    /**
     * Discordのログインへ送る。戻り先で、始めたブラウザと対象のサーバーを state で確かめる。
     */
    public void start(Context context, String stateCookieName, int stateLifetimeSeconds)
    {
        Guild guild = guildWithVerification(context.queryParam("guild"));
        if(context.cookie(DEVICE_COOKIE) == null)
            context.cookie(WebServer.cookie(config, DEVICE_COOKIE, randomToken.get(), DEVICE_COOKIE_SECONDS));
        String state = STATE_PREFIX + guild.getId() + ":" + randomToken.get();
        context.cookie(WebServer.cookie(config, stateCookieName, state, stateLifetimeSeconds));
        context.redirect(oauth.authorizeUrl(state));
    }
    
    /**
     * Discordのログインから戻ってきたときの処理。認証の結果を付けて、認証ページへ戻す。
     *
     * @param state 確かめ済みの state（STATE_PREFIX で始まる）
     */
    public void finish(Context context, String code, String state)
    {
        String guildId = guildIdOf(state);
        Outcome outcome;
        try
        {
            Guild guild = guild(guildId);
            User user = oauth.fetchUser(code);
            String deviceToken = context.cookie(DEVICE_COOKIE);
            String address = ClientAddress.of(context.ip(), context.header(FORWARDED_FOR_HEADER), config.trustedProxies());
            // 端末の印が無い（Cookieを消された）ときは、この認証だけの印にする。ほかの記録とは一致しない
            outcome = vortex.getVerificationService().verify(guild, user.id(), address, 
                    deviceToken == null ? randomToken.get() : deviceToken);
        }
        catch(Exception failure)
        {
            if(failure instanceof InterruptedException)
                Thread.currentThread().interrupt();
            LOG.warn("Verification failed: " + failure);
            outcome = Outcome.FAILED;
        }
        context.redirect("/verify/" + guildId + "?result=" + outcome.key);
    }
    
    private Guild guildWithVerification(String guildId)
    {
        Guild guild = guild(guildId);
        if(vortex.getVerificationService().roleOf(guild) == null)
            throw new NotFoundResponse();
        return guild;
    }
    
    /**
     * Discordの画面で認可を断って戻ってきたときの戻り先。
     *
     * @param state 確かめ済みの state（STATE_PREFIX で始まる）
     */
    public void declined(Context context, String state)
    {
        context.redirect("/verify/" + guildIdOf(state) + "?result=" + Outcome.FAILED.key);
    }
    
    private static String guildIdOf(String state)
    {
        return state.substring(STATE_PREFIX.length()).split(":", 2)[0];
    }
    
    private Guild guild(String guildId)
    {
        if(guildId == null || !guildId.matches("\\d{1,20}"))
            throw new NotFoundResponse();
        Guild guild = vortex.getShardManager().getGuildById(guildId);
        if(guild == null)
            throw new NotFoundResponse();
        return guild;
    }
}
