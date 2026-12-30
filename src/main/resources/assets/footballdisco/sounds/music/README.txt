=== КАК ПОДКЛЮЧИТЬ СВОЮ МУЗЫКУ ===

Музыка НЕ вставлена специально (вы выберете трек позже).

1. Возьмите свой файл в формате .ogg (Vorbis) и назовите его ровно: disco.ogg
2. Если файл в формате .mp3 / .wav — переконвертируйте его в .ogg
   (например, в бесплатном Audacity: Файл -> Экспорт -> Экспорт в OGG Vorbis).
3. Положите disco.ogg В ЭТУ ПАПКУ (с заменой README не нужно):
   <папка игры>/mods/footballdisco-1.0.0.jar откройте архиватором (7-Zip / WinRAR)
   и перейдите в assets/footballdisco/sounds/music/  ->  положите туда disco.ogg
   (или в своём исходном проекте: src/main/resources/assets/footballdisco/sounds/music/disco.ogg
    и пересоберите мод командой gradlew build).
4. Готово: мод уже зарегистрировал звук "footballdisco:disco_music".
5. Файл будет проигрываться во время дискотеки (см. DiscoManager.playDiscoMusic).

Технически: звук описан в assets/footballdisco/sounds.json -> "disco_music" -> файл music/disco.ogg.
