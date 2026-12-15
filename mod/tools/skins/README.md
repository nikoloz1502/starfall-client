Скины Starfall делает скрипт gen.py. Он берёт форму обычного предмета или брони из самого Minecraft (client.jar, текстуры Mojang в репозиторий не кладутся), перекрашивает её в цвета скина в двойном разрешении и добавляет детали: блики, руны, звёзды, трещины, иней, камни и окантовку.

    python gen.py <путь к minecraft-client.jar> out

Потом папку out/assets/starfall копируют в src/main/resources/assets/starfall, а out/java/SkinData.java в src/main/java/dev/starfall/client/skins.
