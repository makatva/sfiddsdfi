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
            case "guide/web" -> "header: Сайты\\ntext: В консоли стойки: domain shop.romashka, для глобальной - isp on.\\ntext: Откройте Редактор сайтов, впишите домен, Загр, измените строки, Сохр.\\ntext: Строки: bg, color, header, menu, title, center, text, icon, button, line.\\ntext: Страница: домен/имя. Ссылка: button: Текст|имя\\ntext: Редирект: redirect: другой.домен\\ntext: Консоль владельца: block домен, unblock, blacklist, disable домен, enable, disabled.\\ntext: Реклама: ads buy домен, ads list, ads price N.\\nbutton: Назад|moogle/guide";
            case "guide/shop" -> "header: Магазин\\ntext: Кнопка покупки: button: Купить хлеб|buy:5:Хлеб\\ntext: Аренда: button: Арендовать|rent:25:Сервер\\ntext: Доллары: железо 1, золото 5, алмаз 10, незерит 25. Нужна точная сумма.\\ntext: Деньги получает владелец компании, ему приходит письмо (mail).\\ntext: Доступ к арендованному серверу выдаёт владелец: /srb member add.\\nbutton: Назад|moogle/guide";
            default -> "title: Страница не найдена\\nbutton: К гайду|moogle/guide";
        };
    }

    private record Hit(String domain, String title, int score) {}

    /** Ranks reachable sites by the words of the query: domain first, then headings, then text. */
    static String search(ServerPlayer player, ComputerBlockEntity computer, String query) {
        var server = player.level().getServer();
        List<String> words = Arrays.stream(query.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(w -> w.length() > 1).toList();
        Map<String, Integer> visits = visits(computer);
        List<Hit> hits = new ArrayList<>();
        List<String> ads = new ArrayList<>();
        for (ServerRackBlockEntity rack : ServerRackBlockEntity.allServers(server)) {
            if (!Web.reachable(player, computer, rack)) continue;
            for (String domain : Web.domains(rack)) {
                if (!Orgs.domainOwner(server, domain).equals(rack.owner())
                        || Market.blocked(player, computer, rack, domain)
                        || Market.disabled(server, rack, domain)) continue;
                String base = Web.path(rack, domain, "");
                if (Web.redirect(rack.getValue(base).orElse("")) != null) continue;
                if (Market.views(server, domain) > 0) ads.add(domain);
                String title = "";
                StringBuilder headings = new StringBuilder();
                StringBuilder body = new StringBuilder();
                for (var entry : rack.entries().entrySet()) {
                    if (!entry.getKey().equals(base) && !entry.getKey().startsWith(base + "/")) continue;
                    for (String line : entry.getValue().split("\\\\n|\n")) {
                        String[] parts = line.split(":", 2);
                        String key = parts.length < 2 ? "" : parts[0].strip().toLowerCase(Locale.ROOT);
                        String value = (parts.length < 2 ? line : parts[1])
                                .replaceAll("&[0-9a-fklmnor]|[\\[\\]]|\\|[^\\]]*", "").strip();
                        boolean heading = key.equals("title") || key.equals("header");
                        if (heading && title.isEmpty() && entry.getKey().equals(base)) title = value;
                        if (!key.equals("bg") && !key.equals("color")) {
                            (heading ? headings : body).append(value.toLowerCase(Locale.ROOT)).append(' ');
                        }
                    }
                }
                int score = score(words, domain, headings.toString(), body.toString());
                if (score > 0) hits.add(new Hit(domain, title, score));
            }
        }
        hits.sort(Comparator.comparingInt(Hit::score)
                .thenComparingInt(h -> visits.getOrDefault(h.domain(), 0)).reversed());

        StringBuilder page = new StringBuilder("header: Moogle: " + query.replace("[", "").replace("]", ""));
        Collections.shuffle(ads);
        for (String domain : ads.subList(0, Math.min(2, ads.size()))) {
            page.append("\\ncenter: &6Реклама\\nbutton: ").append(domain).append('|').append(domain);
            Market.shown(server, domain);
        }
        if (!ads.isEmpty()) page.append("\\nline:");
        for (Hit hit : hits.subList(0, Math.min(8, hits.size()))) {
            page.append("\\nbutton: ").append(hit.domain()).append('|').append(hit.domain());
            if (!hit.title().isEmpty()) page.append("\\ncenter: ").append(hit.title());
        }
        if (hits.isEmpty()) page.append("\\ncenter: Ничего не найдено");
        return page.append("\\nbutton: На главную|moogle").toString();
    }

    private static int score(List<String> words, String domain, String headings, String body) {
        // The last label is the zone and says nothing about the site.
        String name = domain.substring(0, Math.max(0, domain.lastIndexOf('.')));
        String[] tokens = name.split("[._-]+");
        int total = 0;
        int matched = 0;
        for (String word : words) {
            int best = 0;
            for (String variant : new String[] {word, latin(word)}) {
                for (String token : tokens) {
                    if (token.equals(variant)) best = Math.max(best, 100);
                    else if (variant.length() > 2 && token.startsWith(variant)) best = Math.max(best, 70);
                    else if (variant.length() > 3 && typo(token, variant)) best = Math.max(best, 40);
                }
                if (variant.length() > 2 && name.contains(variant)) best = Math.max(best, 50);
            }
            if (headings.contains(word)) best += 30;
            if (body.contains(word)) best += 10;
            if (best > 0) matched++;
            total += best;
        }
        return matched == words.size() && matched > 1 ? total + 100 : total;
    }

    /** True if the words differ by one wrong, missing or extra letter. */
    private static boolean typo(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) return false;
        int i = 0;
        while (i < Math.min(a.length(), b.length()) && a.charAt(i) == b.charAt(i)) i++;
        int skipA = a.length() >= b.length() ? 1 : 0;
        int skipB = b.length() >= a.length() ? 1 : 0;
        return i + skipA <= a.length() && i + skipB <= b.length()
                && a.substring(i + skipA).equals(b.substring(i + skipB));
    }

    /** Russian letters as they are usually written in domains. */
    private static String latin(String word) {
        String from = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя";
        String[] to = {"a", "b", "v", "g", "d", "e", "e", "zh", "z", "i", "y", "k", "l", "m", "n", "o", "p",
                "r", "s", "t", "u", "f", "h", "ts", "ch", "sh", "sch", "", "y", "", "e", "yu", "ya"};
        StringBuilder out = new StringBuilder();
        for (char c : word.toCharArray()) {
            int i = from.indexOf(c);
            out.append(i < 0 ? String.valueOf(c) : to[i]);
        }
        return out.toString();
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
