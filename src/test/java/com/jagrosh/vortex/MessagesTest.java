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
package com.jagrosh.vortex;

import com.jagrosh.vortex.automod.JoinGate;
import com.jagrosh.vortex.automod.SpamRule;
import com.jagrosh.vortex.commands.CommandDescriptions;
import com.jagrosh.vortex.commands.SlashCommand;
import com.jagrosh.vortex.commands.moderation.UserActionCommand;
import com.jagrosh.vortex.config.GuildConfigService.LogType;
import com.jagrosh.vortex.i18n.Language;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.i18n.Messages;
import com.jagrosh.vortex.utils.FormatUtil;
import com.jagrosh.vortex.utils.LogUtil;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;
import static org.junit.Assert.*;

public class MessagesTest
{
    // 処罰として設定できるもの（/settings と /punishment に名前を出す）
    private final static List<Action> PUNISHMENT_ACTIONS = List.of(Action.KICK, Action.MUTE, Action.TEMPMUTE, Action.BAN, Action.TEMPBAN, 
            Action.SOFTBAN, Action.SILENTBAN);
    // モデレーションログの行か、処罰された人へのDMに出るもの
    private final static List<Action> LOGGED_ACTIONS = List.of(Action.BAN, Action.SILENTBAN, Action.TEMPBAN, Action.SOFTBAN, Action.KICK, 
            Action.MUTE, Action.TEMPMUTE, Action.UNMUTE, Action.UNBAN);
    private final static Pattern PLACEHOLDER = Pattern.compile("\\{\\d\\}");
    
    @Test
    public void everyLanguageHasTheSameMessagesWithTheSamePlaceholders() throws Exception
    {
        Properties english = load(Language.ENGLISH);
        for(Language language: Language.values())
        {
            Properties translated = load(language);
            assertEquals("keys of " + language.code, new TreeSet<>(english.stringPropertyNames()), new TreeSet<>(translated.stringPropertyNames()));
            for(String key: english.stringPropertyNames())
                assertEquals("placeholders of " + key + " in " + language.code, 
                        placeholders(english.getProperty(key)), placeholders(translated.getProperty(key)));
        }
    }
    
    @Test
    public void placeholdersAreReplacedWithTheGivenValues()
    {
        Localizer japanese = new Localizer(new Messages(), Language.JAPANESE);
        String line = japanese.text("modlog.timed", "mod", "BAN", "target", "1日");
        assertFalse(line, PLACEHOLDER.matcher(line).find());
        assertTrue(line, line.contains("mod") && line.contains("target") && line.contains("1日"));
    }
    
    @Test
    public void durationIsWrittenInTheLanguage()
    {
        Messages messages = new Messages();
        assertEquals("**2** hours, **30** minutes", FormatUtil.secondsToTime(9000, new Localizer(messages, Language.ENGLISH)));
        assertEquals("**2**時間 **30**分", FormatUtil.secondsToTime(9000, new Localizer(messages, Language.JAPANESE)));
    }
    
    @Test
    public void reasonOfAModlogLineCanBeReadAndReplacedInEveryLanguage()
    {
        for(Language language: Language.values())
        {
            String line = "`[12:34:56]` `[7]` x " + new Localizer(new Messages(), language).text("modlog.user", "mod", "BAN", "target") 
                    + "\n`[ Reason ]` first";
            assertEquals("first", LogUtil.reasonOf(line));
            String updated = LogUtil.withReason(line, "second");
            assertEquals("second", LogUtil.reasonOf(updated));
            assertTrue(updated, updated.startsWith("`[12:34:56]` `[7]` x "));
        }
    }
    
    @Test
    public void everyCommandDescriptionHasAJapaneseTranslation()
    {
        CommandDescriptions descriptions = new CommandDescriptions();
        Set<String> used = new TreeSet<>(descriptions.keys());
        for(SlashCommand command: Vortex.commands(null))
        {
            SlashCommandData data = command.data();
            assertEquals("missing translations of /" + data.getName(), Set.of(), descriptions.addJapanese(data));
            used.removeIf(key -> key.equals(data.getName()) || key.startsWith(data.getName() + "."));
        }
        assertEquals("translations of commands that no longer exist", Set.of(), used);
    }
    
    @Test
    public void insertedValuesAreNotTreatedAsPlaceholders()
    {
        Localizer english = new Localizer(new Messages(), Language.ENGLISH);
        assertEquals("You have received `1` strikes in **{2} server** for: `{0} $1 \\`", 
                english.text("dm.strike", 1, "{2} server", "{0} $1 \\"));
    }
    
    @Test
    public void messagesLookedUpByNameExistInEveryLanguage() throws Exception
    {
        Set<String> keys = new TreeSet<>();
        for(Action action: PUNISHMENT_ACTIONS)
            keys.add("punishment.name." + action.name());
        for(Action action: LOGGED_ACTIONS)
            keys.add("logverb." + action.name());
        for(LogType type: LogType.values())
            keys.add("log." + type.key + ".name");
        for(JoinGate.Rejection rejection: JoinGate.Rejection.values())
        {
            keys.add("joingate.reason." + rejection.key);
            keys.add("dm.joingate." + rejection.key);
        }
        for(SpamRule rule: SpamRule.values())
        {
            keys.add("automod.reason." + rule.key);
            keys.add("automod.spamRule.name." + rule.key);
            keys.add("automod.spamRule.set." + rule.key);
            keys.add("display.spamRule." + rule.key);
        }
        for(SlashCommand command: Vortex.commands(null))
            if(command instanceof UserActionCommand)
            {
                keys.add("action." + command.data().getName() + ".verb");
                keys.add("action." + command.data().getName() + ".past");
            }
        String source = mainSource();
        addKeysFound(keys, source, "requireRange\\(\"(\\w+)\"", "settingName.");
        addKeysFound(keys, source, "new InvalidSettingException\\(\"(\\w+)\"", "settingError.");
        addKeysFound(keys, source, "setStrikes\\(event, [\\w:]+, \"(\\w+)\"\\)", "automod.offense.");
        addKeysFound(keys, source, "(?:\\.text|appendReason|new MessageRef)\\(\\s*\"([\\w.]+[\\w])\"[,)]", "");
        assertTrue("keys found in the source: " + keys.size(), keys.size() > 250);
        for(Language language: Language.values())
        {
            Properties catalog = load(language);
            keys.forEach(key -> assertNotNull(key + " in " + language.code, catalog.getProperty(key)));
        }
    }
    
    @Test
    public void noValueStartsWithARawSpace() throws Exception
    {
        // properties の読み込みは値の先頭の空白を捨てる。先頭に空白が要る文は \u0020 と書く
        for(Language language: Language.values())
            try(BufferedReader reader = new BufferedReader(new InputStreamReader(
                    MessagesTest.class.getResourceAsStream("/messages_" + language.code + ".properties"), StandardCharsets.UTF_8)))
            {
                reader.lines().filter(line -> !line.startsWith("#"))
                        .forEach(line -> assertFalse(language.code + ": " + line, line.matches("[^=]+=\\s.*")));
            }
    }
    
    private static String mainSource() throws Exception
    {
        StringBuilder source = new StringBuilder();
        try(Stream<Path> files = Files.walk(Path.of("src/main/java")))
        {
            for(Path file: files.filter(path -> path.toString().endsWith(".java")).toList())
                source.append(Files.readString(file));
        }
        return source.toString();
    }
    
    private static void addKeysFound(Set<String> keys, String source, String regex, String prefix)
    {
        Matcher matcher = Pattern.compile(regex).matcher(source);
        while(matcher.find())
            keys.add(prefix + matcher.group(1));
    }
    
    private static Properties load(Language language) throws Exception
    {
        Properties properties = new Properties();
        try(Reader reader = new InputStreamReader(MessagesTest.class.getResourceAsStream("/messages_" + language.code + ".properties"), StandardCharsets.UTF_8))
        {
            properties.load(reader);
        }
        return properties;
    }
    
    private static Set<String> placeholders(String message)
    {
        Set<String> found = new TreeSet<>();
        Matcher matcher = PLACEHOLDER.matcher(message);
        while(matcher.find())
            found.add(matcher.group());
        return found;
    }
}
