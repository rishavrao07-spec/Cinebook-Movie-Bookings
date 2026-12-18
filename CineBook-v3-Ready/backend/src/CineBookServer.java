import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import java.security.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.util.concurrent.ConcurrentHashMap;

public class CineBookServer {
    static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    static final Path DATA = Path.of("data", "bookings.tsv");
    static final Path FRONTEND = Path.of("..", "frontend", "dist").toAbsolutePath().normalize();
    static final String[] TIMES = {"11:00", "14:30", "18:00", "21:15"};
    static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    record Movie(String id, String title, String genre, String language, String duration, String certificate, String description, String theater, int price, String industry, String year, String director, String cast, String source, LocalDate releaseDate) {}
    record Booking(String reference, String show, String name, String email, List<String> seats, int total, boolean advance) {}
    static final List<Movie> MOVIES = new ArrayList<>();
    static final Map<String,Movie> BY_ID = new LinkedHashMap<>();
    static void loadCatalog() throws IOException {
        Path file=Path.of("catalog","movies.tsv");
        for(String line:Files.readAllLines(file,StandardCharsets.UTF_8)){
            if(line.isBlank() || line.startsWith("#")) continue;
            String[] a=line.split("\t",-1);
            if(a.length!=15) throw new IOException("Invalid catalog row: "+a[0]);
            Movie m=new Movie(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7],Integer.parseInt(a[8]),a[9],a[10],a[11],a[12],a[13],LocalDate.parse(a[14]));
            if(BY_ID.putIfAbsent(m.id,m)!=null) throw new IOException("Duplicate movie ID "+m.id);
            MOVIES.add(m);
        }
        if(MOVIES.isEmpty()) throw new IOException("Movie catalog is empty.");
    }
    static Movie movie(String id) { Movie m=BY_ID.get(id); if(m==null) throw new Bad(404,"Movie not found."); return m; }
    static boolean upcoming(Movie m) { return m.releaseDate.isAfter(LocalDate.now(ZONE)); }
    static LocalDate firstBookable(Movie m) { LocalDate today=LocalDate.now(ZONE); return m.releaseDate.isAfter(today)?m.releaseDate:today; }
    static String showtimesJson(Movie m) {
        LocalDate start=firstBookable(m);
        StringJoiner dates=new StringJoiner(",","[","]");for(int i=0;i<7;i++) dates.add(q(start.plusDays(i).toString()));
        return "{\"movieId\":"+q(m.id)+",\"upcoming\":"+upcoming(m)+",\"releaseDate\":"+q(m.releaseDate.toString())+",\"dates\":"+dates+",\"times\":"+array(Arrays.asList(TIMES))+",\"now\":"+q(LocalDateTime.now(ZONE).toString())+"}";
    }
    static final Map<String, Booking> BOOKINGS = new LinkedHashMap<>();

    public static void main(String[] args) throws IOException {
        Files.createDirectories(DATA.getParent());
        loadCatalog();
        load();
        loadUsers();
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/api/", CineBookServer::api);
        server.createContext("/", CineBookServer::staticFile);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("CineBook Java API running at http://localhost:" + port + " (" + BOOKINGS.size() + " saved bookings)");
    }
    static void api(HttpExchange x) throws IOException {
        try {
            String path = x.getRequestURI().getPath();
            String method = x.getRequestMethod();
            if (path.equals("/api/register") && method.equals("POST")) {
                Map<String,String> p = form(x);
                String name = p.getOrDefault("name", "").strip(), email = cleanEmail(p.get("email")), password = p.getOrDefault("password", "");
                if (name.length()<2 || name.length()>80 || name.chars().anyMatch(Character::isISOControl)) throw new Bad(400,"Enter a valid name.");
                if (password.length()<8 || password.length()>128) throw new Bad(400,"Password must contain 8–128 characters.");
                synchronized (USERS) {
                    if (USERS.containsKey(email)) throw new Bad(409,"An account with this email already exists.");
                    byte[] salt = new byte[16]; RANDOM.nextBytes(salt);
                    User u = new User(name,email,Base64.getEncoder().encodeToString(salt),hash(password,salt));
                    saveUser(u); USERS.put(email,u); session(x,u); send(x,201,userJson(u));
                }
            } else if (path.equals("/api/login") && method.equals("POST")) {
                Map<String,String> p = form(x); String email = cleanEmail(p.get("email")); String password=p.getOrDefault("password", "");
                User u=USERS.get(email);
                if(password.length()>128 || u==null || !MessageDigest.isEqual(u.hash.getBytes(StandardCharsets.UTF_8),hash(password,Base64.getDecoder().decode(u.salt)).getBytes(StandardCharsets.UTF_8))) throw new Bad(401,"Incorrect email or password.");
                session(x,u); send(x,200,userJson(u));
            } else if (path.equals("/api/me") && method.equals("GET")) {
                send(x,200,userJson(requireUser(x)));
            } else if (path.equals("/api/logout") && method.equals("POST")) {
                SESSIONS.remove(token(x)); x.getResponseHeaders().set("Set-Cookie","cinebook_session=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0"); send(x,200,"{\"ok\":true}");
            } else if (path.equals("/api/my-bookings") && method.equals("GET")) {
                User u=requireUser(x); StringJoiner list=new StringJoiner(",","[","]");
                synchronized(BOOKINGS) { for(Booking b:BOOKINGS.values()) if(b.email.equals(u.email)) list.add(bookingJson(b)); }
                send(x,200,list.toString());
            } else if (path.equals("/api/movies") && method.equals("GET")) {
                LocalDate today = LocalDate.now(ZONE);
                StringJoiner dates = new StringJoiner(",", "[", "]");
                for (int i=0;i<3;i++) dates.add(q(today.plusDays(i).toString()));
                StringJoiner ms = new StringJoiner(",", "[", "]");
                for (Movie m : MOVIES) ms.add(movieJson(m));
                StringJoiner times = new StringJoiner(",", "[", "]");
                for (String t : TIMES) times.add(q(t));
                send(x, 200, "{\"movies\":"+ms+",\"dates\":"+dates+",\"times\":"+times+",\"now\":"+q(LocalDateTime.now(ZONE).toString())+"}");
            } else if (path.equals("/api/showtimes") && method.equals("GET")) {
                Movie m=movie(params(x.getRequestURI().getRawQuery()).get("movie"));
                send(x,200,showtimesJson(m));
            } else if (path.equals("/api/seats") && method.equals("GET")) {
                String show = params(x.getRequestURI().getRawQuery()).get("show");
                Movie m = validateShow(show, true);
                synchronized (BOOKINGS) {
                    send(x, 200, "{\"show\":"+q(show)+",\"price\":"+m.price+",\"booked\":"+array(booked(show))+"}");
                }
            } else if (path.equals("/api/bookings") && method.equals("POST")) {
                User account = requireUser(x);
                String type = x.getRequestHeaders().getFirst("Content-Type");
                if (type == null || !type.toLowerCase(Locale.ROOT).startsWith("application/x-www-form-urlencoded")) throw new Bad(415, "Unsupported request format.");
                byte[] body = x.getRequestBody().readNBytes(8193);
                if (body.length > 8192) throw new Bad(413, "Request too large.");
                Map<String,String> p = params(new String(body, StandardCharsets.UTF_8));
                String show = p.get("show"); Movie m = validateShow(show, true);
                String name = account.name, email = account.email;
                if (name.length()<2 || name.length()>80 || name.chars().anyMatch(Character::isISOControl)) throw new Bad(400, "Enter a valid name (2–80 characters).");
                if (email.length()>150 || !EMAIL.matcher(email).matches() || email.chars().anyMatch(Character::isISOControl)) throw new Bad(400, "Enter a valid email address.");
                List<String> seats = Arrays.asList(p.getOrDefault("seats", "").split(",", -1));
                if (seats.size()>8 || new HashSet<>(seats).size()!=seats.size() || seats.stream().anyMatch(s -> !s.matches("[A-F][1-8]"))) throw new Bad(400, "Choose 1–8 different seats.");
                Booking b;
                synchronized (BOOKINGS) {
                    if (!Collections.disjoint(booked(show), seats)) throw new Bad(409, "Some selected seats are no longer available. Please select again.");
                    String ref;
                    do { ref = "CB-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT); } while (BOOKINGS.containsKey(ref));
                    b = new Booking(ref, show, name, email, List.copyOf(seats), seats.size()*m.price, upcoming(m));
                    persist(b); BOOKINGS.put(ref,b);
                }
                send(x, 201, bookingJson(b));
            } else if (path.equals("/api/lookup") && method.equals("POST")) {
                User account = requireUser(x);
                byte[] body = x.getRequestBody().readNBytes(8193);
                if(body.length>8192) throw new Bad(413,"Request too large.");
                Map<String,String> p = params(new String(body, StandardCharsets.UTF_8));
                Booking b;
                synchronized (BOOKINGS) { b = BOOKINGS.get(p.getOrDefault("reference", "").strip().toUpperCase(Locale.ROOT)); }
                if (b == null || !b.email.equals(account.email)) throw new Bad(404, "No booking matches that reference and email.");
                send(x,200,bookingJson(b));
            } else { throw new Bad(404, "Endpoint not found."); }
        } catch (Bad e) { send(x,e.status,"{\"error\":"+q(e.getMessage())+"}"); }
        catch (IllegalArgumentException e) { send(x,400,"{\"error\":\"Invalid request.\"}"); }
        catch (Exception e) { e.printStackTrace(); send(x,500,"{\"error\":\"Server error. Please try again.\"}"); }
        finally { x.close(); }
    }
    record User(String name,String email,String salt,String hash) {}
    record Session(String email,Instant expiry) {}
    static final Path USER_DATA=Path.of("data","users.tsv");
    static final SecureRandom RANDOM=new SecureRandom();
    static final Map<String,User> USERS=new ConcurrentHashMap<>();
    static final Map<String,Session> SESSIONS=new ConcurrentHashMap<>();
    static String cleanEmail(String email){String e=email==null?"":email.strip().toLowerCase(Locale.ROOT);if(e.length()>150||!EMAIL.matcher(e).matches()||e.chars().anyMatch(Character::isISOControl))throw new Bad(400,"Enter a valid email address.");return e;}
    static Map<String,String> form(HttpExchange x)throws IOException {String t=x.getRequestHeaders().getFirst("Content-Type");if(t==null||!t.toLowerCase(Locale.ROOT).startsWith("application/x-www-form-urlencoded"))throw new Bad(415,"Unsupported request format.");byte[] b=x.getRequestBody().readNBytes(8193);if(b.length>8192)throw new Bad(413,"Request too large.");return params(new String(b,StandardCharsets.UTF_8));}
    static String hash(String password,byte[] salt)throws GeneralSecurityException {PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),salt,600000,256);try{return Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded());}finally{spec.clearPassword();}}
    static String userJson(User u){return "{\"name\":"+q(u.name)+",\"email\":"+q(u.email)+"}";}
    static String token(HttpExchange x){String c=x.getRequestHeaders().getFirst("Cookie");if(c!=null)for(String part:c.split(";")){String v=part.strip();if(v.startsWith("cinebook_session="))return v.substring(17);}return "";}
    static User requireUser(HttpExchange x){String key=token(x);Session s=SESSIONS.get(key);if(s==null||!s.expiry.isAfter(Instant.now())){SESSIONS.remove(key);throw new Bad(401,"Please sign in to continue.");}User u=USERS.get(s.email);if(u==null)throw new Bad(401,"Please sign in again.");return u;}
    static void session(HttpExchange x,User u){SESSIONS.remove(token(x));SESSIONS.entrySet().removeIf(e->!e.getValue().expiry.isAfter(Instant.now()));byte[] b=new byte[32];RANDOM.nextBytes(b);String key=Base64.getUrlEncoder().withoutPadding().encodeToString(b);SESSIONS.put(key,new Session(u.email,Instant.now().plus(Duration.ofHours(12))));x.getResponseHeaders().set("Set-Cookie","cinebook_session="+key+"; Path=/; HttpOnly; SameSite=Strict; Max-Age=43200");}
    static void saveUser(User u)throws IOException{Path temp=Files.createTempFile(USER_DATA.getParent(),"users-",".tmp");try{List<String> lines=new ArrayList<>();for(User old:USERS.values())lines.add(userLine(old));lines.add(userLine(u));Files.write(temp,lines,StandardCharsets.UTF_8);try{Files.move(temp,USER_DATA,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException ex){Files.move(temp,USER_DATA,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temp);}}
    static String userLine(User u){return Base64.getEncoder().encodeToString(u.name.getBytes(StandardCharsets.UTF_8))+"\t"+u.email+"\t"+u.salt+"\t"+u.hash;}
    static void loadUsers()throws IOException{if(!Files.exists(USER_DATA))return;for(String l:Files.readAllLines(USER_DATA,StandardCharsets.UTF_8)){if(l.isBlank())continue;String[] a=l.split("\t",-1);if(a.length!=4)throw new IOException("Invalid users file");USERS.put(a[1],new User(new String(Base64.getDecoder().decode(a[0]),StandardCharsets.UTF_8),a[1],a[2],a[3]));}}
    static Movie validateShow(String show, boolean future) {
        if (show == null) throw new Bad(400,"Select a showtime.");
        String[] s = show.split("_",-1);
        if(s.length!=3 || !Arrays.asList(TIMES).contains(s[2])) throw new Bad(400,"Invalid showtime.");
        Movie m = BY_ID.get(s[0]); if(m==null) throw new Bad(400,"Unknown movie.");
        try {
            LocalDate date=LocalDate.parse(s[1]); LocalDate first=firstBookable(m);
            if(future && (date.isBefore(first) || date.isAfter(first.plusDays(6)) || !LocalDateTime.of(date,LocalTime.parse(s[2])).isAfter(LocalDateTime.now(ZONE)))) throw new Bad(400,"That showtime is no longer available. Choose another.");
        } catch(DateTimeException e){ throw new Bad(400,"Invalid date."); }
        return m;
    }
    static Set<String> booked(String show){ Set<String> all=new TreeSet<>(); for(Booking b:BOOKINGS.values()) if(b.show.equals(show)) all.addAll(b.seats); return all; }
    static Map<String,String> params(String raw){
        Map<String,String> out=new HashMap<>(); if(raw==null || raw.isEmpty()) return out;
        for(String pair:raw.split("&")){String[] a=pair.split("=",2); out.put(URLDecoder.decode(a[0],StandardCharsets.UTF_8), URLDecoder.decode(a.length==2?a[1]:"",StandardCharsets.UTF_8));} return out;
    }
    static String q(String s){ StringBuilder b=new StringBuilder("\""); for(char c:s.toCharArray()){ switch(c){case '"'->b.append("\\\"");case '\\'->b.append("\\\\");default->{if(c<32)b.append(String.format("\\u%04x",(int)c));else b.append(c);}}}return b.append('"').toString(); }
    static String array(Collection<String> items){StringJoiner j=new StringJoiner(",","[","]");items.forEach(a->j.add(q(a)));return j.toString();}
    static String movieJson(Movie m){return "{\"id\":"+q(m.id)+",\"title\":"+q(m.title)+",\"genre\":"+q(m.genre)+",\"language\":"+q(m.language)+",\"duration\":"+q(m.duration)+",\"certificate\":"+q(m.certificate)+",\"industry\":"+q(m.industry)+",\"year\":"+q(m.year)+",\"director\":"+q(m.director)+",\"cast\":"+q(m.cast)+",\"source\":"+q(m.source)+",\"description\":"+q(m.description)+",\"theater\":"+q(m.theater)+",\"price\":"+m.price+",\"poster\":"+q("/posters/"+m.id+".jpg")+",\"releaseDate\":"+q(m.releaseDate.toString())+",\"upcoming\":"+upcoming(m)+"}";}
    static String bookingJson(Booking b){ Movie m=validateShow(b.show,false);String[] s=b.show.split("_");return "{\"reference\":"+q(b.reference)+",\"movie\":"+q(m.title)+",\"theater\":"+q(m.theater)+",\"date\":"+q(s[1])+",\"time\":"+q(s[2])+",\"name\":"+q(b.name)+",\"seats\":"+array(b.seats)+",\"total\":"+b.total+",\"advance\":"+b.advance+",\"status\":"+q(b.advance?"PRE-BOOKED (DEMO)":"CONFIRMED (DEMO)")+"}"; }
    static String enc(String s){return Base64.getUrlEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
    static String dec(String s){return new String(Base64.getUrlDecoder().decode(s),StandardCharsets.UTF_8);}
    static String line(Booking b){return String.join("\t",b.reference,b.show,enc(b.name),enc(b.email),String.join(",",b.seats),String.valueOf(b.total),String.valueOf(b.advance));}
    static void persist(Booking b) throws IOException {
        Path temp=Files.createTempFile(DATA.getParent(),"booking-",".tmp");
        try { List<String> lines=new ArrayList<>(); for(Booking old:BOOKINGS.values()) lines.add(line(old));lines.add(line(b)); Files.write(temp,lines,StandardCharsets.UTF_8); try{Files.move(temp,DATA,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temp,DATA,StandardCopyOption.REPLACE_EXISTING);} } finally {Files.deleteIfExists(temp);}
    }
    static void load() throws IOException { if(!Files.exists(DATA))return; for(String line:Files.readAllLines(DATA,StandardCharsets.UTF_8)){if(line.isBlank())continue;String[] a=line.split("\t",-1); if(a.length!=6 && a.length!=7)throw new IOException("Invalid booking data file.");Booking b=new Booking(a[0],a[1],dec(a[2]),dec(a[3]),List.of(a[4].split(",")),Integer.parseInt(a[5]),a.length==7 && Boolean.parseBoolean(a[6]));BOOKINGS.put(b.reference,b);} }
    static void send(HttpExchange x,int status,String content)throws IOException{byte[] bytes=content.getBytes(StandardCharsets.UTF_8);x.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");x.getResponseHeaders().set("Cache-Control","no-store");x.getResponseHeaders().set("X-Content-Type-Options","nosniff");x.sendResponseHeaders(status,bytes.length);x.getResponseBody().write(bytes);}
    static void staticFile(HttpExchange x)throws IOException{
        try{ if(!x.getRequestMethod().equals("GET")){send(x,405,"{\"error\":\"Method not allowed.\"}");return;}
            String path=x.getRequestURI().getPath();Path file=FRONTEND.resolve(path.substring(1)).normalize();if(!file.startsWith(FRONTEND)){send(x,403,"{\"error\":\"Forbidden.\"}");return;}
            if(path.equals("/"))file=FRONTEND.resolve("index.html");if(!Files.isRegularFile(file)){send(x,404,"{\"error\":\"Frontend not built or file not found. Run npm run build, or use Vite at localhost:5173.\"}");return;}
            String n=file.toString();String mime=n.endsWith(".html")?"text/html; charset=utf-8":n.endsWith(".js")?"text/javascript; charset=utf-8":n.endsWith(".css")?"text/css; charset=utf-8":n.endsWith(".svg")?"image/svg+xml":n.endsWith(".jpg")||n.endsWith(".jpeg")?"image/jpeg":"application/octet-stream";
            x.getResponseHeaders().set("Content-Type",mime);x.getResponseHeaders().set("X-Content-Type-Options","nosniff");x.sendResponseHeaders(200,Files.size(file));Files.copy(file,x.getResponseBody());
        }finally{x.close();}
    }
    static class Bad extends RuntimeException{final int status;Bad(int status,String message){super(message);this.status=status;}}
}
