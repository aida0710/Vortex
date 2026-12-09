/*
 * Copyright 2017 John Grosh (john.a.grosh@gmail.com).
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
package com.jagrosh.vortex.logging;

import com.jagrosh.vortex.Constants;
import java.util.Collections;
import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.automod.AutoMod;
import com.jagrosh.vortex.database.managers.GuildSettingsDataManager.GuildSettings;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.utils.FixedCache;
import com.jagrosh.vortex.utils.FormatUtil;
import com.jagrosh.vortex.utils.LogUtil;
import com.jagrosh.vortex.utils.LogUtil.ParsedAuditReason;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.audit.AuditLogChange;
import net.dv8tion.jda.api.audit.AuditLogEntry;
import net.dv8tion.jda.api.audit.AuditLogKey;
import net.dv8tion.jda.api.entities.*;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.exceptions.PermissionException;
import net.dv8tion.jda.api.utils.FileUpload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 *
 * @author John Grosh (john.a.grosh@gmail.com)
 */
public class ModLogger
{
    private final static Logger LOG = LoggerFactory.getLogger(ModLogger.class);
    // ケース番号を探すときにさかのぼる、モデレーションログのメッセージ数
    private final static int CASE_SEARCH_MESSAGES = 100;
    // ログの行「`[HH:mm:ss]` `[番号]` …」で、番号が始まる位置
    private final static int CASE_NUMBER_OFFSET = 15;
    
    private final HashMap<Long,Integer> caseNum = new HashMap<>();
    private final HashSet<Long> needsUpdate = new HashSet<>();
    // BANのあと、この分数以内に同じモデレーターがBANを解除したら、ソフトBANとして扱う
    private final static int SOFTBAN_WINDOW_MINUTES = 2;
    
    /**
     * モデレーションログに書いたBANの行。あとでソフトBANと分かったときに、同じケース番号で書き直すために覚えておく。
     */
    private record BanLog(CompletableFuture<Message> message, OffsetDateTime time, int caseNumber) {}
    
    private final FixedCache<String, BanLog> banLogCache = new FixedCache<>(1000);
    private final Vortex vortex;
    private boolean isStarted = false;
    
    public ModLogger(Vortex vortex)
    {
        this.vortex = vortex;
    }
    
    public void start()
    {
        if(isStarted)
            return;
        isStarted=true;
        vortex.getThreadpool().scheduleWithFixedDelay(()->
        {
            try
            {
                Set<Long> toUpdate;
                synchronized(needsUpdate)
                {
                    toUpdate = new HashSet<>(needsUpdate);
                    needsUpdate.clear();
                }
                if(!toUpdate.isEmpty())
                {
                    LOG.debug("Modlog updating " + toUpdate.size() + " guilds: " + toUpdate.toString());
                    try
                    {
                        toUpdate.parallelStream().forEach(gid -> 
                        {
                            long time = System.currentTimeMillis();
                            update(vortex.getShardManager().getGuildById(gid), 40);
                            long diff = System.currentTimeMillis() - time;
                            if(diff > 15000)
                                LOG.warn("Took " + diff + "ms to update " + gid);
                        });
                    } catch(Exception ex)
                    {
                        LOG.error("Exception thrown during modlog update loop: "+ex);
                        ex.printStackTrace();
                    }
                }
            } catch(Exception ex)
            {
                ex.printStackTrace();
            }
        }, 0, 3, TimeUnit.SECONDS);
    }
    
    public void setNeedUpdate(Guild guild)
    {
        if(vortex.getDatabase().settings.getSettings(guild).getModLogChannel(guild)==null)
            return;
        vortex.getThreadpool().schedule(() -> 
        {
            synchronized(needsUpdate)
            {
                needsUpdate.add(guild.getIdLong());
            }
        }, 3, TimeUnit.SECONDS);
    }
    
    public Set<Long> getPending()
    {
        Set<Long> toUpdate;
        synchronized(needsUpdate)
        {
            toUpdate = new HashSet<>(needsUpdate);
        }
        return toUpdate;
    }
    
    public int updateCase(Guild guild, int num, String reason)
    {
        TextChannel modlog = vortex.getDatabase().settings.getSettings(guild).getModLogChannel(guild);
        if(modlog==null)
            return -1;
        else if(!modlog.canTalk() || !guild.getSelfMember().hasPermission(modlog, Permission.MESSAGE_HISTORY))
            return -2;
        List<Message> list = modlog.getHistory().retrievePast(100).complete();
        Message m = null;
        int thiscase = 0;
        for(Message msg: list)
        {
            thiscase = LogUtil.isCase(msg, num);
            if(thiscase!=0)
            {
                m = msg;
                break;
            }
        }
        if(m==null)
            return num==-1 ? -4 : -3;
        m.editMessage(LogUtil.withReason(m.getContentRaw(), FormatUtil.filterEveryone(reason))).queue();
        return thiscase;
    }
    
    public void postCleanCase(Member moderator, OffsetDateTime now, int numMessages, GuildMessageChannel target, String criteria, String reason, FileUpload deletedMessages)
    {
        TextChannel modlog = vortex.getDatabase().settings.getSettings(moderator.getGuild()).getModLogChannel(moderator.getGuild());
        if(modlog==null || !modlog.canTalk())
            return;
        getCaseNumberAsync(modlog, i ->
        {
            try
            {
                modlog.sendMessage(FormatUtil.filterEveryone(LogUtil.modlogCleanFormat(vortex.localizer(moderator.getGuild()), now, 
                                vortex.getDatabase().settings.getSettings(moderator.getGuild()).getTimezone(), 
                                i, moderator.getUser(), numMessages, target, criteria, reason)))
                        .addFiles(deletedMessages).queue();
            }
            catch(PermissionException ignore) {}
        });
    }
    
    public void postStrikeCase(Member moderator, OffsetDateTime now, int givenStrikes, int oldStrikes, int newStrikes, User target, String reason)
    {
        TextChannel modlog = vortex.getDatabase().settings.getSettings(moderator.getGuild()).getModLogChannel(moderator.getGuild());
        if(modlog==null || !modlog.canTalk())
            return;
        getCaseNumberAsync(modlog, i -> 
        {
            modlog.sendMessage(FormatUtil.filterEveryone(LogUtil.modlogStrikeFormat(vortex.localizer(moderator.getGuild()), now, 
                    vortex.getDatabase().settings.getSettings(moderator.getGuild()).getTimezone(), i, 
                    moderator.getUser(), givenStrikes, oldStrikes, newStrikes, target, reason))).queue();
        });
    }
    
    public void postPardonCase(Member moderator, OffsetDateTime now, int pardonedStrikes, int oldStrikes, int newStrikes, User target, String reason)
    {
        TextChannel modlog = vortex.getDatabase().settings.getSettings(moderator.getGuild()).getModLogChannel(moderator.getGuild());
        if(modlog==null || !modlog.canTalk())
            return;
        getCaseNumberAsync(modlog, i -> 
        {
            modlog.sendMessage(FormatUtil.filterEveryone(LogUtil.modlogPardonFormat(vortex.localizer(moderator.getGuild()), now, 
                    vortex.getDatabase().settings.getSettings(moderator.getGuild()).getTimezone(), i, 
                    moderator.getUser(), pardonedStrikes, oldStrikes, newStrikes, target, reason))).queue();
        });
    }
    
    public void postRaidmodeCase(Member moderator, OffsetDateTime now, boolean enabled, String reason)
    {
        TextChannel modlog = vortex.getDatabase().settings.getSettings(moderator.getGuild()).getModLogChannel(moderator.getGuild());
        if(modlog==null || !modlog.canTalk())
            return;
        getCaseNumberAsync(modlog, i -> 
        {
            
            modlog.sendMessage(FormatUtil.filterEveryone(LogUtil.modlogRaidFormat(vortex.localizer(moderator.getGuild()), now, 
                    vortex.getDatabase().settings.getSettings(moderator.getGuild()).getTimezone(), i, 
                    moderator.getUser(), enabled, reason))).queue();
        });
    }
    
    /**
     * ケースではない知らせ（サーバー破壊の検知など）を、モデレーションログのチャンネルに書く。
     * チャンネルが未設定か、書けないときは何もしない。
     */
    public void postAlert(Guild guild, String alert)
    {
        TextChannel modlog = vortex.getDatabase().settings.getSettings(guild).getModLogChannel(guild);
        if(modlog == null || !modlog.canTalk())
            return;
        modlog.sendMessage(FormatUtil.filterEveryone(Constants.WARNING + " " + alert))
                .setAllowedMentions(Collections.emptySet()).queue(sent -> {}, failure -> {});
    }
    
    public void postPseudoCase(Member moderator, OffsetDateTime now, Action act, User target, int minutes, String reason)
    {
        TextChannel modlog = vortex.getDatabase().settings.getSettings(moderator.getGuild()).getModLogChannel(moderator.getGuild());
        if(modlog==null || !modlog.canTalk())
            return;
        ZoneId timezone = vortex.getDatabase().settings.getSettings(moderator.getGuild()).getTimezone();
        getCaseNumberAsync(modlog, i -> 
        {
            modlog.sendMessage(FormatUtil.filterEveryone(minutes > 0 ? 
                            LogUtil.modlogTimeFormat(vortex.localizer(moderator.getGuild()), now, timezone, i, moderator.getUser(), act, minutes, target, reason) :
                            LogUtil.modlogUserFormat(vortex.localizer(moderator.getGuild()), now, timezone, i, moderator.getUser(), act, target, reason))).queue();
        });
    }
    
    // private methods
    
    @SuppressWarnings("unchecked")
    private void update(Guild guild, int limit) // not async
    {
        if(guild==null)
            return;
        GuildSettings gs = vortex.getDatabase().settings.getSettings(guild);
        TextChannel modlog = gs.getModLogChannel(guild);
        if(modlog==null || !modlog.canTalk() || !modlog.getGuild().getSelfMember().hasPermission(Permission.VIEW_AUDIT_LOGS))
            return;
        Role mRole = gs.getMutedRole(guild);
        long auditDiff = 0;
        try
        {
            long time = System.currentTimeMillis();
            List<AuditLogEntry> list = guild.retrieveAuditLogs().cache(false).limit(limit).submit().get(5, TimeUnit.SECONDS);
            auditDiff = System.currentTimeMillis() - time;
            LOG.debug("Retrieved " + list.size() + " logs from " + guild.getId());
            if(auditDiff > 5000)
                LOG.warn("Took " + auditDiff + "ms to retrieve audit logs from " + guild.getId());
            for(AuditLogEntry ale: vortex.getDatabase().auditcache.filterUncheckedEntries(list)) 
            {
                Action act = null;
                long minutes = 0;
                switch(ale.getType())
                {
                    case BAN: 
                        act = Action.BAN; 
                        break;
                    case KICK: 
                        act = Action.KICK; 
                        break;
                    case UNBAN: 
                        act = Action.UNBAN; 
                        break;
                    case MEMBER_UPDATE:
                        AuditLogChange change = ale.getChangeByKey("communication_disabled_until");
                        if(change==null)
                            break;
                        try
                        {
                            minutes = ale.getTimeCreated().minusSeconds(30).until(OffsetDateTime.parse((String)change.getNewValue()), ChronoUnit.MINUTES);
                        }
                        catch (Exception ex) {}
                        act = minutes == 0 ? Action.UNMUTE : Action.TEMPMUTE;
                        break;
                    case MEMBER_ROLE_UPDATE:
                        if(mRole==null)
                            break;
                        AuditLogChange added = ale.getChangeByKey(AuditLogKey.MEMBER_ROLES_ADD);
                        if(added!=null)
                        {
                            if (((ArrayList<HashMap<String,String>>)added.getNewValue()).stream().anyMatch(hm -> hm.get("id").equals(mRole.getId())))
                            {
                                act = Action.MUTE;
                                break;
                            }
                        }
                        AuditLogChange removed = ale.getChangeByKey(AuditLogKey.MEMBER_ROLES_REMOVE);
                        if(removed!=null)
                        {
                            if (((ArrayList<HashMap<String,String>>)removed.getNewValue()).stream().anyMatch(hm -> hm.get("id").equals(mRole.getId())))
                            {
                                act = Action.UNMUTE;
                                break;
                            }
                        }
                        break;
                    default:
                }
                if(act!=null)
                {
                    User mod = ale.getUser();
                    if(ale.getJDA().getSelfUser().equals(mod) && act==Action.MUTE && AutoMod.RESTORE_MUTE_ROLE_AUDIT.equals(ale.getReason()))
                        continue; // restoring muted role shouldn't trigger a log entry
                    String reason = ale.getReason()==null ? "" : ale.getReason();
                    User target = vortex.getShardManager().getUserById(ale.getTargetIdLong());
                    if(target==null)
                        target = modlog.getJDA().retrieveUserById(ale.getTargetIdLong()).submit().get(5, TimeUnit.SECONDS);
                    ZoneId timezone = vortex.getDatabase().settings.getSettings(guild).getTimezone();
                    Localizer t = vortex.localizer(guild);
                    if(mod.isBot())
                    {
                        ParsedAuditReason parsed = LogUtil.parse(guild, reason);
                        if(parsed!=null)
                        {
                            mod = parsed.moderator.getUser();
                            reason = parsed.reason;
                            minutes = parsed.minutes;
                            if(minutes>0)
                            {
                                if(act==Action.BAN)
                                    act = Action.TEMPBAN;
                                else if(act==Action.MUTE)
                                    act = Action.TEMPMUTE;
                            }
                        }
                    }
                    String banCacheKey = banCacheKey(ale, mod);
                    if(act==Action.UNBAN) // check for softban
                    {
                        if(banLogCache.contains(banCacheKey))
                        {
                            BanLog banLog = banLogCache.get(banCacheKey);
                            Message banMsg = banLog.message().get(5, TimeUnit.SECONDS);
                            if(banMsg != null && banMsg.getTimeCreated().plusMinutes(SOFTBAN_WINDOW_MINUTES).isAfter(ale.getTimeCreated()))
                            {
                                // This is a softban, because the user was banned by the same mod within the past 2 minutes
                                // We need to edit the existing modlog entry instead of making a new one.
                                // BANの行の語を置き換えるのではなく、同じケース番号でソフトBANの行を作り直す（行の文は言語で変わるため）。
                                // 理由は、今の行に書かれているもの（/reason で直されているかもしれない）を引き継ぐ
                                banMsg.editMessage(FormatUtil.filterEveryone(LogUtil.modlogUserFormat(t, banLog.time(), timezone, banLog.caseNumber(), 
                                        mod, Action.SOFTBAN, target, LogUtil.reasonOf(banMsg.getContentRaw())))).queue();
                                continue;
                            }
                            vortex.getDatabase().tempbans.clearBan(guild, ale.getTargetIdLong());
                        }
                    }
                    if(act==Action.UNMUTE)
                    {
                        vortex.getDatabase().tempmutes.removeMute(guild, ale.getTargetIdLong());
                    }
                    int caseNumber = getCaseNumber(modlog);
                    String msg = FormatUtil.filterEveryone(minutes > 0 ? 
                            LogUtil.modlogTimeFormat(t, ale.getTimeCreated(), timezone, caseNumber, mod, act, minutes, target, reason) :
                            LogUtil.modlogUserFormat(t, ale.getTimeCreated(), timezone, caseNumber, mod, act, target, reason));
                    if(act==Action.BAN)
                        banLogCache.put(banCacheKey, new BanLog(modlog.sendMessage(msg).submit(), ale.getTimeCreated(), caseNumber));
                    else
                        modlog.sendMessage(msg).queue();
                }
            }
        }
        catch (TimeoutException ex)
        {
            LOG.warn("Retreiving audit logs for " + guild + " took longer than 5 seconds! Audit: " + auditDiff + "ms, Msg: " + ex.getMessage());
        }
        catch(Exception ex)
        {
            LOG.error("Exception thrown during modlog update: "+ex);
            ex.printStackTrace();
        }
    }
    
    private int getCaseNumber(TextChannel tc) // not async
    {
        Integer known = takeKnownCaseNumber(tc.getGuild());
        if(known != null)
            return known;
        return takeCaseNumberAfter(tc.getGuild(), tc.getHistory().retrievePast(CASE_SEARCH_MESSAGES).complete());
    }
    
    private int getCaseNumber(Message m)
    {
        if(m.getAuthor().getIdLong() != m.getJDA().getSelfUser().getIdLong())
            return -1;
        if(!m.getContentRaw().startsWith("`["))
            return -1;
        try
        {
            return Integer.parseInt(m.getContentRaw().substring(CASE_NUMBER_OFFSET, m.getContentRaw().indexOf("]` ",CASE_NUMBER_OFFSET)));
        }
        catch(Exception e)
        {
            return -1;
        }
    }
    
    private void getCaseNumberAsync(TextChannel tc, Consumer<Integer> result)
    {
        Integer known = takeKnownCaseNumber(tc.getGuild());
        if(known != null)
            result.accept(known);
        else
            tc.getHistory().retrievePast(CASE_SEARCH_MESSAGES).queue(list -> result.accept(takeCaseNumberAfter(tc.getGuild(), list)));
    }
    
    /**
     * @return 次に使うケース番号。このサーバーの番号をまだ数えていなければnull
     */
    private Integer takeKnownCaseNumber(Guild guild)
    {
        synchronized(caseNum)
        {
            Integer num = caseNum.get(guild.getIdLong());
            if(num != null)
                caseNum.put(guild.getIdLong(), num+1);
            return num;
        }
    }
    
    /**
     * モデレーションログの直近のメッセージから最後のケース番号を探し、その次の番号を返す。
     */
    private int takeCaseNumberAfter(Guild guild, List<Message> recentModlogMessages)
    {
        synchronized(caseNum)
        {
            // 履歴を取得している間に、別のスレッドが先に数え終えていることがある
            Integer known = caseNum.get(guild.getIdLong());
            if(known == null)
                known = recentModlogMessages.stream().mapToInt(this::getCaseNumber).filter(num -> num != -1).findFirst().orElse(0) + 1;
            caseNum.put(guild.getIdLong(), known+1);
            return known;
        }
    }
    
    private static String banCacheKey(AuditLogEntry ale, User mod)
    {
        return ale.getGuild().getId()+"|"+ale.getTargetId()+"|"+mod.getId();
    }
}
