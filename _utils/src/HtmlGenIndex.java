import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public class HtmlGenIndex {

    private static final String INDEX_FILE = "\\index.html";
    private static final String POST_DIR = "\\html\\post";
    private static final String LIST_OPEN = "<ul class=\"index\">";
    private static final String TITLE_SUFFIX = " · Jame";
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("yyyy.MM.dd");
    private static final Pattern TITLE_TAG = Pattern.compile("<title>(.*?)</title>", Pattern.DOTALL);

    public static void main(String[] args) throws Exception {
        run(System.getProperty("user.dir"));
    }

    public static void run(String projectPath) throws Exception {
        List<Post> posts = collect(projectPath + POST_DIR);
        if (posts.isEmpty()) {
            System.out.println("html/post 下没有可用的文章");
            return;
        }

        // 新的在前；同一天的保持文件读取顺序（List.sort 是稳定排序）
        posts.sort(Comparator.comparing((Post p) -> p.date).reversed());

        String indexPath = projectPath + INDEX_FILE;
        String html = new String(Files.readAllBytes(Paths.get(indexPath)), StandardCharsets.UTF_8);

        int open = html.indexOf(LIST_OPEN);
        if (open < 0) {
            throw new IllegalStateException("index.html 里找不到 " + LIST_OPEN);
        }
        int bodyStart = open + LIST_OPEN.length();
        int close = html.indexOf("</ul>", bodyStart);
        if (close < 0) {
            throw new IllegalStateException("ul.index 没有闭合标签");
        }

        String result = html.substring(0, bodyStart) + "\n" + render(posts) + html.substring(close);
        Files.write(Paths.get(indexPath), result.getBytes(StandardCharsets.UTF_8));

        System.out.println("已写入 " + posts.size() + " 条");
        System.out.println("  最新: " + posts.get(0).date + "  " + posts.get(0).title);
        System.out.println("  最早: " + posts.get(posts.size() - 1).date + "  " + posts.get(posts.size() - 1).title);
    }

    private static List<Post> collect(String dir) {
        File folder = new File(dir);
        File[] files = folder.listFiles((d, name) -> name.endsWith(".html"));
        List<Post> posts = new ArrayList<>();
        if (files == null) {
            return posts;
        }

        for (File file : files) {
            try {
                String html = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                Document doc = Jsoup.parse(html, "UTF-8");

                Element h1 = doc.selectFirst("article h1");
                if (h1 == null) {
                    System.out.println("跳过 " + file.getName() + "：缺少 h1");
                    continue;
                }

                String iso = "";
                Element time = doc.selectFirst("article time");
                if (time != null) {
                    iso = time.attr("datetime").trim();
                    if (iso.isEmpty()) {
                        iso = time.text().trim().replace('.', '-');
                    }
                }
                LocalDate date;
                try {
                    date = iso.isEmpty()
                            ? java.time.Instant.ofEpochMilli(file.lastModified())
                                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                            : LocalDate.parse(iso);
                } catch (Exception e) {
                    date = java.time.Instant.ofEpochMilli(file.lastModified())
                            .atZone(java.time.ZoneId.systemDefault()).toLocalDate();
                }

                String title = h1.text().trim();
                try {
                    if (syncTitle(file, html, title)) {
                        System.out.println("title 已同步: " + file.getName() + " -> " + title + TITLE_SUFFIX);
                    }
                } catch (Exception e) {
                    System.out.println("警告 " + file.getName() + "：同步 title 失败（忽略，列表仍会写入）");
                }

                posts.add(new Post(file.getName().replace(".html", ""), date, title));
            } catch (Exception e) {
                System.out.println("跳过 " + file.getName() + "：" + e.getMessage());
            }
        }
        return posts;
    }

    /**
     * 把文章页的 <title> 对齐成 h1 的文本。只替换标签内部，返回是否发生了改动。
     */
    private static boolean syncTitle(File file, String html, String title) throws IOException {
        String want = title + TITLE_SUFFIX;
        Matcher matcher = TITLE_TAG.matcher(html);
        if (!matcher.find()) {
            System.out.println("警告 " + file.getName() + "：找不到 <title> 标签");
            return false;
        }
        String current = matcher.group(1);
        if (want.equals(current)) {
            return false;
        }

        String updated = html.substring(0, matcher.start(1)) + escape(want) + html.substring(matcher.end(1));
        Files.write(file.toPath(), updated.getBytes(StandardCharsets.UTF_8));
        return true;
    }

    private static String render(List<Post> posts) {
        StringBuilder sb = new StringBuilder();
        for (Post p : posts) {
            sb.append("                <li>\n")
                    .append("                    <a href=\"/html/post/").append(p.id).append("\">\n")
                    .append("                        <time datetime=\"").append(p.date).append("\">")
                    .append(p.date.format(DISPLAY)).append("</time>\n")
                    .append("                        <span>").append(escape(p.title)).append("</span>\n")
                    .append("                    </a>\n")
                    .append("                </li>\n");
        }
        return sb.toString();
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static class Post {
        final String id;
        final LocalDate date;
        final String title;

        Post(String id, LocalDate date, String title) {
            this.id = id;
            this.date = date;
            this.title = title;
        }
    }
}
