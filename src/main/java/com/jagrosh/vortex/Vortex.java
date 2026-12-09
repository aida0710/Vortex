/*
 * Copyright 2018 John Grosh (jagrosh).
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

import com.jagrosh.vortex.automod.AutoMod;
import com.jagrosh.vortex.automod.BotGate;
import com.jagrosh.vortex.backup.BackupStore;
import com.jagrosh.vortex.verification.VerificationHasher;
import com.jagrosh.vortex.verification.VerificationService;
import java.nio.file.Path;
import com.jagrosh.vortex.automod.NukeWatcher;
import com.jagrosh.vortex.automod.StrikeHandler;
import com.jagrosh.vortex.commands.CommandRegistry;
import com.jagrosh.vortex.commands.SlashCommand;
import com.jagrosh.vortex.commands.automod.*;
import com.jagrosh.vortex.commands.general.InfoCommands;
import com.jagrosh.vortex.commands.tools.*;
import com.jagrosh.vortex.config.GuildConfigService;
import com.jagrosh.vortex.commands.moderation.*;
import com.jagrosh.vortex.commands.settings.*;
import com.jagrosh.vortex.database.Database;
import com.jagrosh.vortex.i18n.Language;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.i18n.Messages;
import com.jagrosh.vortex.logging.BasicLogger;
import com.jagrosh.vortex.logging.MessageCache;
import com.jagrosh.vortex.logging.ModLogger;
import com.jagrosh.vortex.moderation.ModerationService;
import com.jagrosh.vortex.web.WebConfig;
import com.jagrosh.vortex.web.WebServer;
import com.typesafe.config.Config;
import com.typesafe.config.ConfigFactory;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.dv8tion.jda.api.OnlineStatus;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.sharding.DefaultShardManagerBuilder;
import net.dv8tion.jda.api.sharding.ShardManager;
import net.dv8tion.jda.api.utils.MemberCachePolicy;
import net.dv8tion.jda.api.utils.cache.CacheFlag;

/**
 *
 * @author John Grosh (jagrosh)
 */
public class Vortex
{
    // サーバーの構成の控えを置く場所。データベースと同じ data ディレクトリ（Dockerではボリューム）の中
    private final static Path BACKUP_DIRECTORY = Path.of("data", "backups");
    // 認証の記録のハッシュに使う鍵。データベースのファイルとは別に置く
    private final static Path VERIFICATION_KEY_FILE = Path.of("data", "verification.key");
    // 期限の過ぎた認証の記録を消す間隔
    private final static int VERIFICATION_CLEANUP_HOURS = 24;
    
    private final static String CONFIG_FILE = "application.conf";
    // 定期処理とリンク解決に使うスレッド数。AutoModのリンク解決が同時に走っても詰まらない程度
    private final static int THREADPOOL_SIZE = 16;
    // 期限切れの一時BANを解除する間隔
    private final static int UNBAN_CHECK_MINUTES = 2;
    // 期限切れの一時ミュート・一時スローモードを解除する間隔
    private final static int UNMUTE_CHECK_SECONDS = 45;
    
    private final ScheduledExecutorService threadpool;
    private final Database database;
    private final ShardManager shards;
    private final ModLogger modlog;
    private final BasicLogger basiclog;
    private final MessageCache messages;
    private final AutoMod automod;
    private final StrikeHandler strikehandler;
    private final NukeWatcher nukeWatcher;
    private final BotGate botGate;
    private final BackupStore backupStore;
    private final VerificationService verification;
    private final WebConfig webConfig;
    private final ModerationService moderation;
    private final GuildConfigService guildConfig;
    private final Messages messageCatalog = new Messages();
    private final Language defaultLanguage;
    private final Config config;
    
    public Vortex() throws Exception
    {
        // 起動したディレクトリの application.conf があれば読む。無ければ既定値と環境変数だけで動く
        if(System.getProperty("config.file") == null && new File(CONFIG_FILE).exists())
            System.setProperty("config.file", CONFIG_FILE);
        config = ConfigFactory.load();
        defaultLanguage = Language.ofCode(config.getString("default-language"));
        if(defaultLanguage == null)
            throw new IllegalArgumentException("default-language must be one of: en, ja");
        threadpool = Executors.newScheduledThreadPool(THREADPOOL_SIZE, r -> new Thread(r, "vortex"));
        database = new Database(config.getString("database.host"), 
                                       config.getString("database.username"), 
                                       config.getString("database.password"));
        modlog = new ModLogger(this);
        basiclog = new BasicLogger(this, config);
        messages = new MessageCache();
        automod = new AutoMod(this, config);
        strikehandler = new StrikeHandler(this);
        nukeWatcher = new NukeWatcher(this);
        botGate = new BotGate(this);
        backupStore = new BackupStore(BACKUP_DIRECTORY);
        verification = new VerificationService(this, VerificationHasher.withKeyFile(VERIFICATION_KEY_FILE));
        webConfig = WebConfig.from(config);
        moderation = new ModerationService(this);
        guildConfig = new GuildConfigService(this);
        shards = DefaultShardManagerBuilder.create(config.getString("bot-token"), Constants.INTENTS)
                .setMemberCachePolicy(MemberCachePolicy.ALL)
                .enableCache(CacheFlag.MEMBER_OVERRIDES, CacheFlag.VOICE_STATE)
                .disableCache(CacheFlag.EMOJI, CacheFlag.STICKER, CacheFlag.SOUNDBOARD_SOUNDS, CacheFlag.ACTIVITY, 
                        CacheFlag.CLIENT_STATUS, CacheFlag.ONLINE_STATUS, CacheFlag.SCHEDULED_EVENTS)
                .setBulkDeleteSplittingEnabled(false)
                .setRequestTimeoutRetry(true)
                .addEventListeners(new Listener(this), new CommandRegistry(this, commands(this)))
                .setStatus(OnlineStatus.DO_NOT_DISTURB)
                .setActivity(Activity.playing("loading..."))
                .build();
        
        modlog.start();
        if(webConfig.enabled())
            new WebServer(this, webConfig).start();
        
        threadpool.scheduleWithFixedDelay(verification::deleteExpiredRecords, 0, VERIFICATION_CLEANUP_HOURS, TimeUnit.HOURS);
        threadpool.scheduleWithFixedDelay(() -> database.tempbans.checkUnbans(shards), 0, UNBAN_CHECK_MINUTES, TimeUnit.MINUTES);
        threadpool.scheduleWithFixedDelay(() -> database.tempmutes.checkUnmutes(shards, database.settings), 0, UNMUTE_CHECK_SECONDS, TimeUnit.SECONDS);
        threadpool.scheduleWithFixedDelay(() -> database.tempslowmodes.checkSlowmode(shards), 0, UNMUTE_CHECK_SECONDS, TimeUnit.SECONDS);
    }
    
    
    /**
     * @return Botが持つ全部のスラッシュコマンド
     */
    public static List<SlashCommand> commands(Vortex vortex)
    {
        List<SlashCommand> commands = new ArrayList<>();
        commands.addAll(UserActionCommand.all(vortex));
        commands.add(new StrikeCommand(vortex, false));
        commands.add(new StrikeCommand(vortex, true));
        commands.add(new CheckCommand(vortex));
        commands.add(new BanSearchCommand(vortex));
        commands.add(new ReasonCommand(vortex));
        commands.add(new RaidModeCommand(vortex));
        commands.add(new SlowmodeCommand(vortex));
        commands.add(new LockdownCommand(vortex));
        commands.add(new VoiceKickCommand(vortex));
        commands.add(new VoiceMoveCommand(vortex));
        commands.add(new SettingsCommand(vortex));
        commands.add(new LogChannelCommand(vortex));
        commands.add(new TimezoneCommand(vortex));
        commands.add(new RoleSettingCommand(vortex, false));
        commands.add(new RoleSettingCommand(vortex, true));
        commands.add(new PunishmentCommand(vortex));
        commands.add(new AutomodCommand(vortex));
        commands.add(new FilterCommand(vortex));
        commands.add(new IgnoreCommand(vortex));
        commands.add(new InviteWhitelistCommand(vortex));
        commands.add(new CleanCommand(vortex));
        commands.add(new SetupCommand(vortex));
        commands.add(new AnnounceCommand(vortex));
        commands.add(new AuditCommand(vortex));
        commands.add(new LookupCommand(vortex));
        commands.add(new BackupCommand(vortex));
        commands.addAll(ToolCommands.all(vortex));
        commands.addAll(InfoCommands.all(vortex));
        commands.add(new LanguageCommand(vortex));
        commands.addAll(ProtectionCommands.all(vortex));
        commands.add(new VerificationCommand(vortex));
        return commands;
    }
    
    // Getters
    public Database getDatabase()
    {
        return database;
    }
    
    public ScheduledExecutorService getThreadpool()
    {
        return threadpool;
    }
    
    public ShardManager getShardManager()
    {
        return shards;
    }
    
    public ModLogger getModLogger()
    {
        return modlog;
    }
    
    public BasicLogger getBasicLogger()
    {
        return basiclog;
    }
    
    public MessageCache getMessageCache()
    {
        return messages;
    }
    
    public AutoMod getAutoMod()
    {
        return automod;
    }
    
    public StrikeHandler getStrikeHandler()
    {
        return strikehandler;
    }
    
    public NukeWatcher getNukeWatcher()
    {
        return nukeWatcher;
    }
    
    public BotGate getBotGate()
    {
        return botGate;
    }
    
    public BackupStore getBackupStore()
    {
        return backupStore;
    }
    
    public VerificationService getVerificationService()
    {
        return verification;
    }
    
    /**
     * @return Webの設定画面と認証ページの設定
     */
    public WebConfig getWebConfig()
    {
        return webConfig;
    }
    
    public ModerationService getModerationService()
    {
        return moderation;
    }
    
    public GuildConfigService getGuildConfigService()
    {
        return guildConfig;
    }
    
    /**
     * @return そのサーバーの言語で文を取り出す口。サーバーが言語を選んでいなければ、Botの既定の言語
     */
    public Localizer localizer(Guild guild)
    {
        Language chosen = database.settings.getSettings(guild).getLanguage();
        return new Localizer(messageCatalog, chosen == null ? defaultLanguage : chosen);
    }
    
    public Messages getMessageCatalog()
    {
        return messageCatalog;
    }
    
    public Language getDefaultLanguage()
    {
        return defaultLanguage;
    }
    
    public Config getConfig()
    {
        return config;
    }
    
    /**
     * @param args the command line arguments
     * @throws java.lang.Exception
     */
    public static void main(String[] args) throws Exception
    {
        new Vortex();
    }
}
