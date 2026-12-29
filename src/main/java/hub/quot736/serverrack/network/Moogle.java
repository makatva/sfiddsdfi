package hub.quot736.serverrack.network;

import com.mrcrayfish.furniture.refurbished.blockentity.ComputerBlockEntity;
import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/** The built-in search engine and mod guide. Needs no server. */
final class Moogle {
    private static final String VISITS = "server_rack_bridge:visits";
    static final String HISTORY = "server_rack_bridge:history";
    private static final String ISP = "server_rack_bridge:isp";

    static String home(ComputerBlockEntity computer) {
        StringBuilder page = new StringBuilder("title: &9M&co&eo&9g&al&ce\\ncenter: Введите запрос в строку сверху");
        List<String> top = visits(computer).entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(4).map(Map.Entry::getKey).toList();
        if (!top.isEmpty()) {
            page.append("\\ncenter: Часто посещаемые\\nmenu: ");
            for (String site : top) page.append('[').append(site).append('|').append(site).append(']');
        }
        return page.append("\\nbutton: Гайд по моду|moogle/guide").toString();
    }

    static String guide(String path) {
        return switch (path) {
            case "guide" -> "header: Гайд по моду\\ntext: Стойки, сети, консоль и сайты\\nbutton: Стойка и питание|moogle/guide/rack\\nbutton: Сети и мессенджер|moogle/guide/net\\nbutton: Консоль|moogle/guide/console\\nbutton: Компании|moogle/guide/company\\nbutton: Сайты|moogle/guide/web\\nbutton: Магазин|moogle/guide/shop\\nbutton: Moogle|moogle";
            case "guide/rack" -> "header: Стойка\\ntext: Поставьте стойку и протяните провод от генератора wrench-ключом.\\ntext: Откройте стойку рукой и вставьте CPU, RAM и диск.\\ntext: Local работает в проводной сети, Global - по всему миру и держит свои чанки загруженными.\\ntext: Обычные детали греются: поставьте рядом лёд, снег или воду. Креативные не греются.\\ntext: Терминал данных показывает записи стоек, ему нужно только питание.\\nbutton: Назад|moogle/guide";
            case "guide/net" -> "header: Сети\\ntext: netset сеть пароль - войти в сеть (на компьютере).\\ntext: /srb network сеть пароль - для стойки.\\ntext: Messenger: local - по проводу, global - через Global стойку.\\ntext: isp list, isp connect имя - выход в интернет.\\ntext: Провайдер видит историю поиска своих клиентов.\\nbutton: Назад|moogle/guide";
            case "guide/console" -> "header: Консоль\\ntext: Компьютер: help, ipconfig, net view, connect 1, ping, nslookup, isp, mail, history.\\ntext: Стойка: dir, type, set, del, find, systeminfo, domain, isp on, isp log, exit.\\nbutton: Назад|moogle/guide";
            case "guide/company" -> "header: Компании\\ntext: /srb create company имя\\ntext: /srb claim имя - привязать стойку\\ntext: /srb member add ник имя\\ntext: /srb owner ник имя - назначить владельца, ему идут деньги\\ntext: /srb name, /srb info, /srb release\\nbutton: Назад|moogle/guide";
            case "guide/web" -> "header: Сайты\\ntext: В консоли стойки: domain shop.romashka, для глобальной - isp on.\\ntext: Откройте Редактор сайтов, впишите домен, Загр, измените строки, Сохр.\\ntext: Строки: bg, color, header, menu, title, center, text, icon, button, line.\\ntext: Страница: домен/имя. Ссылка: button: Текст|имя\\nbutton: Назад|moogle/guide";
            case "guide/shop" -> "header: Магазин\\ntext: Кнопка покупки: button: Купить хлеб|buy:5:Хлеб\\ntext: Аренда: button: Арендовать|rent:25:Сервер\\ntext: Доллары: железо 1, золото 5, алмаз 10, незерит 25. Нужна точная сумма.\\ntext: Деньги получает владелец компании, ему приходит письмо (mail).\\ntext: Доступ к арендованному серверу выдаёт владелец: /srb member add.\\nbutton: Назад|moogle/guide";
            default -> "title: Страница не найдена\\nbutton: К гайду|moogle/guide";
        };
    }

    /** Looks for the words in the domains and pages this computer can reach. */
    static String search(ServerPlayer player, ComputerBlockEntity computer, String query) {
        String words = query.toLowerCase(Locale.ROOT);
        StringBuilder page = new StringBuilder("header: Moogle: " + query.replace("[", "").replace("]", ""));
        int found = 0;
        for (ServerRackBlockEntity rack : ServerRackBlockEntity.allServers(player.level().getServer())) {
            if (!Web.reachable(player, computer, rack)) continue;
            for (String domain : Web.domains(rack)) {
                if (found >= 8
                        || !Orgs.domainOwner(player.level().getServer(), domain).equals(rack.owner())) continue;
                String base = Web.path(rack, domain, "");
                boolean match = domain.contains(words) || rack.entries().entrySet().stream()
                        .anyMatch(e -> (e.getKey().equals(base) || e.getKey().startsWith(base + "/"))
                                && e.getValue().toLowerCase(Locale.ROOT).contains(words));
                if (!match) continue;
                page.append("\\nbutton: ").append(domain).append('|').append(domain);
                found++;
            }
        }
        if (found == 0) page.append("\\ncenter: Ничего не найдено");
        return page.append("\\nbutton: На главную|moogle").toString();
    }

    private static Map<String, Integer> visits(ComputerBlockEntity computer) {
        Map<String, Integer> result = new HashMap<>();
        for (String line : computer.getPersistentData().getStringOr(VISITS, "").split("\n")) {
            int split = line.lastIndexOf('=');
            if (split > 0) result.put(line.substring(0, split), Integer.parseInt(line.substring(split + 1)));
        }
        return result;
    }

    static void visited(ComputerBlockEntity computer, String domain) {
        Map<String, Integer> visits = visits(computer);
        if (visits.size() >= 30 && !visits.containsKey(domain)) return;
        visits.merge(domain, 1, Integer::sum);
        StringBuilder out = new StringBuilder();
        visits.forEach((site, count) -> out.append(site).append('=').append(count).append('\n'));
        computer.getPersistentData().putString(VISITS, out.toString());
        computer.setChanged();
    }

    /** Remembers the request on the computer and, when it uses a provider, in the provider's log. */
    static void record(ServerPlayer player, ComputerBlockEntity computer, String query) {
        var data = computer.getPersistentData();
        String clean = query.replace('\n', ' ').replace('\t', ' ');
        List<String> lines = new ArrayList<>(Arrays.asList(data.getStringOr(HISTORY, "").split("\n")));
        lines.removeIf(String::isEmpty);
        lines.add(player.getName().getString() + ": " + clean);
        while (lines.size() > 20) lines.remove(0);
        data.putString(HISTORY, String.join("\n", lines));
        computer.setChanged();
        String provider = data.getStringOr(ISP, "");
        if (!provider.isEmpty()) {
            String pc = data.getStringOr(Net.NAME_KEY, "");
            if (pc.isEmpty()) pc = "PC-" + Math.floorMod(computer.getComputerPos().hashCode(), 10000);
            Orgs.logSearch(player.level().getServer(),
                    provider + "\t" + pc + "\t" + player.getName().getString() + "\t" + clean);
        }
    }
}
