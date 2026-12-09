/*
 * Copyright 2016-2021 John Grosh (jagrosh).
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
package com.jagrosh.vortex.commands.moderation;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.automod.DeadlineCharSequence;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.utils.LogUtil;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.EmbedType;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageHistory;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.utils.FileUpload;

/**
 * 条件に合うメッセージをまとめて削除する。ピン留めされたメッセージは消さない。
 */
public class CleanCommand extends ModeratorCommand
{
    private final static String COUNT_OPTION = "count";
    private final static String USER_OPTION = "user";
    private final static String BOTS_OPTION = "bots";
    private final static String EMBEDS_OPTION = "embeds";
    private final static String LINKS_OPTION = "links";
    private final static String IMAGES_OPTION = "images";
    private final static String TEXT_OPTION = "text";
    private final static String REGEX_OPTION = "regex";
    
    private final static Pattern LINK_PATTERN = Pattern.compile("https?:\\/\\/.+");
    private final static int MIN_COUNT = 2;
    private final static int MAX_COUNT = 1000;
    // 条件だけを指定して件数を省いたときに調べる件数
    private final static int DEFAULT_COUNT = 100;
    // Discordが1回のリクエストで返す・一括削除できるメッセージ数の上限
    private final static int MESSAGES_PER_REQUEST = 100;
    // 一括削除できるのは2週間以内のメッセージだけ。境目のメッセージで失敗しないよう1時間短くする
    private final static int BULK_DELETE_MAX_AGE_HOURS = 14*24 - 1;
    // 1メッセージあたりの正規表現の照合時間の上限。重い正規表現で処理が止まらないようにする
    private final static long REGEX_TIME_LIMIT_NANOS = 50_000_000L;
    
    public CleanCommand(Vortex vortex)
    {
        super(vortex, Permission.MESSAGE_MANAGE, Permission.MESSAGE_HISTORY);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("clean", "Deletes many messages at once; pinned messages are kept")
                .addOptions(new OptionData(OptionType.INTEGER, COUNT_OPTION, "Number of recent messages to look through (default "+DEFAULT_COUNT+" when a filter is given)", false)
                        .setRequiredRange(MIN_COUNT, MAX_COUNT))
                .addOption(OptionType.USER, USER_OPTION, "Only messages from this user", false)
                .addOption(OptionType.BOOLEAN, BOTS_OPTION, "Messages from bots", false)
                .addOption(OptionType.BOOLEAN, EMBEDS_OPTION, "Messages with embeds", false)
                .addOption(OptionType.BOOLEAN, LINKS_OPTION, "Messages containing links", false)
                .addOption(OptionType.BOOLEAN, IMAGES_OPTION, "Messages with images or videos", false)
                .addOption(OptionType.STRING, TEXT_OPTION, "Messages containing this text", false)
                .addOption(OptionType.STRING, REGEX_OPTION, "Messages that fully match this regex", false);
    }
    
    /**
     * 削除するメッセージの条件。条件が1つも無ければ、調べたメッセージを全部消す。
     */
    private record Criteria(User user, boolean bots, boolean embeds, boolean links, boolean images, String text, Pattern regex)
    {
        private boolean isEmpty()
        {
            return user == null && !bots && !embeds && !links && !images && text == null && regex == null;
        }
        
        private boolean matches(Message message)
        {
            if(isEmpty())
                return true;
            if(user != null && message.getAuthor().getIdLong() == user.getIdLong())
                return true;
            if(bots && message.getAuthor().isBot())
                return true;
            if(embeds && !message.getEmbeds().isEmpty())
                return true;
            if(links && LINK_PATTERN.matcher(message.getContentRaw()).find())
                return true;
            if(images && hasImage(message))
                return true;
            if(text != null && message.getContentRaw().toLowerCase().contains(text))
                return true;
            return regex != null && matchesRegex(message.getContentRaw());
        }
        
        private boolean matchesRegex(String content)
        {
            try
            {
                return regex.matcher(new DeadlineCharSequence(content, System.nanoTime() + REGEX_TIME_LIMIT_NANOS)).matches();
            }
            catch(DeadlineCharSequence.DeadlineExceededException tooSlow)
            {
                return false;
            }
        }
        
        /**
         * @return モデレーションログに書く、削除の条件
         */
        private String describe(Localizer t)
        {
            if(isEmpty())
                return t.text("clean.criteria.all");
            List<String> used = new ArrayList<>();
            if(bots) used.add(t.text("clean.criteria.bots"));
            if(embeds) used.add(t.text("clean.criteria.embeds"));
            if(links) used.add(t.text("clean.criteria.links"));
            if(images) used.add(t.text("clean.criteria.images"));
            if(regex != null) used.add("`"+regex.pattern()+"`");
            if(user != null) used.add(user.getId());
            if(text != null) used.add("\""+text+"\"");
            return String.join(" ", used);
        }
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        GuildMessageChannel channel = event.getGuildChannel();
        if(!ensureBotPermissions(event, Permission.MESSAGE_MANAGE, Permission.MESSAGE_HISTORY))
            return;
        TextChannel modlog = vortex.getDatabase().settings.getSettings(event.getGuild()).getModLogChannel(event.getGuild());
        if(modlog != null && channel.getIdLong() == modlog.getIdLong())
        {
            event.reply(Replies.warning(t.text("clean.notInModlog"))).setEphemeral(true).queue();
            return;
        }
        Pattern regex;
        try
        {
            regex = event.getOption(REGEX_OPTION, option -> Pattern.compile(option.getAsString()));
        }
        catch(PatternSyntaxException invalidRegex)
        {
            event.reply(Replies.error(t.text("clean.invalidRegex", invalidRegex.getDescription()))).setEphemeral(true).queue();
            return;
        }
        Criteria criteria = new Criteria(event.getOption(USER_OPTION, OptionMapping::getAsUser), 
                event.getOption(BOTS_OPTION, false, OptionMapping::getAsBoolean), event.getOption(EMBEDS_OPTION, false, OptionMapping::getAsBoolean), 
                event.getOption(LINKS_OPTION, false, OptionMapping::getAsBoolean), event.getOption(IMAGES_OPTION, false, OptionMapping::getAsBoolean), 
                event.getOption(TEXT_OPTION, option -> option.getAsString().toLowerCase()), regex);
        Integer count = event.getOption(COUNT_OPTION, OptionMapping::getAsInt);
        if(count == null && criteria.isEmpty())
        {
            event.reply(Replies.warning(t.text("clean.needsCriteria"))).setEphemeral(true).queue();
            return;
        }
        int lookThrough = count == null ? DEFAULT_COUNT : count;
        
        // 履歴の取得と削除には時間がかかるので、応答を保留して別スレッドで進める。
        // 応答は実行した本人にだけ見せる（チャンネルに結果のメッセージを残さない）
        event.deferReply(true).queue();
        runDeferred(event, () -> clean(event, channel, criteria, lookThrough));
    }
    
    private void clean(SlashCommandInteractionEvent event, GuildMessageChannel channel, Criteria criteria, int lookThrough)
    {
        Localizer t = text(event);
        OffsetDateTime earliest = event.getTimeCreated().minusHours(BULK_DELETE_MAX_AGE_HOURS);
        List<Message> recent = retrieveRecent(channel, lookThrough, earliest);
        boolean reachedTwoWeeks = recent.stream().anyMatch(message -> message.getTimeCreated().isBefore(earliest));
        List<Message> toDelete = recent.stream()
                .filter(message -> !message.getTimeCreated().isBefore(earliest))
                .filter(message -> !message.isPinned())
                .filter(criteria::matches)
                .collect(Collectors.toList());
        String note = reachedTwoWeeks ? t.text("clean.twoWeekNote") : "";
        if(toDelete.isEmpty())
        {
            event.getHook().sendMessage(Replies.warning(t.text("clean.nothing", note))).queue();
            return;
        }
        try
        {
            deleteAll(channel, toDelete);
        }
        catch(RuntimeException failure)
        {
            event.getHook().sendMessage(Replies.error(t.text("clean.failed", toDelete.size()))).queue();
            return;
        }
        event.getHook().sendMessage(Replies.success(t.text("clean.done", toDelete.size(), note))).queue();
        byte[] cleanedText = LogUtil.logMessagesBackwards(t.text("basiclog.cleanedMessagesTitle"), toDelete).getBytes(StandardCharsets.UTF_8);
        vortex.getModLogger().postCleanCase(event.getMember(), event.getTimeCreated(), toDelete.size(), channel, criteria.describe(t), null, 
                FileUpload.fromData(cleanedText, "CleanedMessages.txt"));
    }
    
    /**
     * @return 新しい順に最大 limit 件。earliest より古いメッセージに届いたら、そこで取得をやめる
     */
    private static List<Message> retrieveRecent(GuildMessageChannel channel, int limit, OffsetDateTime earliest)
    {
        List<Message> messages = new ArrayList<>();
        MessageHistory history = channel.getHistory();
        while(messages.size() < limit)
        {
            List<Message> page = history.retrievePast(Math.min(MESSAGES_PER_REQUEST, limit - messages.size())).complete();
            if(page.isEmpty())
                break;
            messages.addAll(page);
            if(page.get(page.size()-1).getTimeCreated().isBefore(earliest))
                break;
        }
        return messages;
    }
    
    private static void deleteAll(GuildMessageChannel channel, List<Message> messages)
    {
        for(int start = 0; start < messages.size(); start += MESSAGES_PER_REQUEST)
        {
            List<Message> batch = messages.subList(start, Math.min(start + MESSAGES_PER_REQUEST, messages.size()));
            // 一括削除のAPIは2件以上でないと使えない
            if(batch.size() == 1)
                batch.get(0).delete().complete();
            else
                channel.deleteMessages(batch).complete();
        }
    }
    
    private static boolean hasImage(Message message)
    {
        return message.getAttachments().stream().anyMatch(attachment -> attachment.isImage() || attachment.isVideo())
                || message.getEmbeds().stream().anyMatch(embed -> embed.getType() == EmbedType.IMAGE || embed.getImage() != null || embed.getVideoInfo() != null);
    }
}
