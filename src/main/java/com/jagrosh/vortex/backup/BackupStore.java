/*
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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.json.JSONObject;

/**
 * サーバーごとの控えを、ファイルとして何世代か保存する。
 */
public class BackupStore
{
    // 1つのサーバーで残す控えの数。サーバーを壊されたあとに控えを作られても、壊される前の控えが残るよう、世代を持つ
    public final static int MAX_BACKUPS_PER_GUILD = 10;
    private final static String FILE_SUFFIX = ".json";
    
    private final Path directory;
    
    /**
     * @param directory 控えを置くディレクトリ。サーバーごとのディレクトリを、この下に作る
     */
    public BackupStore(Path directory)
    {
        this.directory = directory;
    }
    
    public synchronized void save(long guildId, ServerBackup backup)
    {
        try
        {
            Path guildDirectory = Files.createDirectories(directory.resolve(Long.toString(guildId)));
            Files.writeString(guildDirectory.resolve(backup.createdEpochSeconds() + FILE_SUFFIX), backup.toJson().toString(), StandardCharsets.UTF_8);
            List<Path> newestFirst = files(guildId);
            for(Path old: newestFirst.subList(Math.min(MAX_BACKUPS_PER_GUILD, newestFirst.size()), newestFirst.size()))
                Files.delete(old);
        }
        catch(IOException failure)
        {
            throw new UncheckedIOException(failure);
        }
    }
    
    /**
     * @return 控えの一覧。新しいものが先
     */
    public synchronized List<ServerBackup> list(long guildId)
    {
        try
        {
            return files(guildId).stream().map(BackupStore::read).toList();
        }
        catch(IOException failure)
        {
            throw new UncheckedIOException(failure);
        }
    }
    
    private List<Path> files(long guildId) throws IOException
    {
        Path guildDirectory = directory.resolve(Long.toString(guildId));
        if(!Files.isDirectory(guildDirectory))
            return List.of();
        try(Stream<Path> found = Files.list(guildDirectory))
        {
            return found.filter(file -> file.getFileName().toString().endsWith(FILE_SUFFIX))
                    .sorted(Comparator.comparingLong(BackupStore::createdEpochSeconds).reversed())
                    .toList();
        }
    }
    
    private static long createdEpochSeconds(Path file)
    {
        String name = file.getFileName().toString();
        return Long.parseLong(name.substring(0, name.length() - FILE_SUFFIX.length()));
    }
    
    private static ServerBackup read(Path file)
    {
        try
        {
            return ServerBackup.fromJson(new JSONObject(Files.readString(file, StandardCharsets.UTF_8)));
        }
        catch(IOException failure)
        {
            throw new UncheckedIOException(failure);
        }
    }
}
