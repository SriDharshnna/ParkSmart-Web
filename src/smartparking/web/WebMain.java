package smartparking.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import smartparking.core.ParkingException;
import smartparking.core.ParkingManager;
import smartparking.model.Vehicle;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Web entry point for hosting ParkSmart. Reuses the original ParkingManager
 * (synchronized allocation, FIFO waiting queue, fee rules) unchanged and
 * exposes it over HTTP with a small browser UI. No third-party dependencies.
 */
public final class WebMain {
    private static final Path JOURNAL = Path.of(
            System.getenv().getOrDefault("PARKING_HISTORY", "parking_history.csv"));
    private static final ParkingManager MANAGER = new ParkingManager(JOURNAL);

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", WebMain::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("ParkSmart web server listening on port " + port);
    }

    private static void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            switch (path) {
                case "/" -> send(ex, 200, "text/html; charset=utf-8", PAGE);
                case "/api/state" -> send(ex, 200, "application/json", stateJson());
                case "/api/enter" -> {
                    String body = readBody(ex);
                    String msg = MANAGER.enter(field(body, "plate"),
                            Vehicle.Type.valueOf(field(body, "type")));
                    send(ex, 200, "application/json", okJson(msg));
                }
                case "/api/exit" -> {
                    String body = readBody(ex);
                    String mins = field(body, "minutes");
                    Long simulated = (mins == null || mins.isBlank())
                            ? null : Long.parseLong(mins.trim());
                    ParkingManager.Receipt r = MANAGER.exit(field(body, "plate"), simulated);
                    send(ex, 200, "application/json", okJson(
                            r.number() + " exited " + r.slot() + ". " + r.minutes()
                                    + " min, fee Rs. " + r.fee() + "."));
                }
                case "/api/cancel" -> {
                    String plate = field(readBody(ex), "plate");
                    MANAGER.cancelWaiting(plate);
                    send(ex, 200, "application/json",
                            okJson(plate + " removed from waiting queue."));
                }
                case "/api/rush" -> {
                    // Two worker threads submit 12 car requests, like the desktop demo.
                    Thread a = new Thread(() -> rush(1, 6), "Gate A");
                    Thread b = new Thread(() -> rush(7, 12), "Gate B");
                    a.start(); b.start(); a.join(); b.join();
                    send(ex, 200, "application/json",
                            okJson("Rush simulated: 12 cars submitted via Gate A and Gate B."));
                }
                case "/api/history" -> {
                    String csv = Files.exists(JOURNAL)
                            ? Files.readString(JOURNAL) : "time,plate,type,slot,minutes,fee_inr,demo\n";
                    ex.getResponseHeaders().set("Content-Disposition",
                            "attachment; filename=parking_history.csv");
                    send(ex, 200, "text/csv; charset=utf-8", csv);
                }
                default -> send(ex, 404, "application/json", "{\"error\":\"Not found\"}");
            }
        } catch (ParkingException | IllegalArgumentException e) {
            send(ex, 400, "application/json",
                    "{\"error\":\"" + esc(String.valueOf(e.getMessage())) + "\"}");
        } catch (Exception e) {
            send(ex, 500, "application/json",
                    "{\"error\":\"" + esc(String.valueOf(e.getMessage())) + "\"}");
        }
    }

    private static void rush(int from, int to) {
        for (int i = from; i <= to; i++) {
            try {
                MANAGER.enter(String.format("TN33RUSH%02d", i), Vehicle.Type.CAR);
            } catch (ParkingException ignored) {
                // Already parked/waiting from an earlier rush; skip.
            }
        }
    }

    private static String stateJson() {
        ParkingManager.Snapshot s = MANAGER.snapshot();
        StringBuilder b = new StringBuilder("{\"slots\":[");
        for (int i = 0; i < s.slots().size(); i++) {
            ParkingManager.SlotView v = s.slots().get(i);
            if (i > 0) b.append(',');
            b.append("{\"id\":\"").append(v.id())
             .append("\",\"type\":\"").append(v.type())
             .append("\",\"number\":")
             .append(v.number() == null ? "null" : "\"" + esc(v.number()) + "\"")
             .append('}');
        }
        b.append("],\"waiting\":[");
        for (int i = 0; i < s.waiting().size(); i++) {
            ParkingManager.QueueView q = s.waiting().get(i);
            if (i > 0) b.append(',');
            b.append("{\"number\":\"").append(esc(q.number()))
             .append("\",\"type\":\"").append(q.type()).append("\"}");
        }
        b.append("],\"events\":[");
        for (int i = 0; i < s.events().size(); i++) {
            if (i > 0) b.append(',');
            b.append('"').append(esc(s.events().get(i))).append('"');
        }
        b.append("],\"revenue\":").append(s.revenue())
         .append(",\"completed\":").append(s.completed()).append('}');
        return b.toString();
    }

    private static String okJson(String msg) {
        return "{\"message\":\"" + esc(msg) + "\"}";
    }

    private static String readBody(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static String field(String json, String name) {
        Matcher m = Pattern.compile(
                "\"" + name + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json == null ? "" : json);
        return m.find() ? m.group(1) : null;
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    private static void send(HttpExchange ex, int status, String type, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static final String PAGE = """
            <!DOCTYPE html>
            <html lang="en"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>ParkSmart | Parking simulator</title>
            <style>
              body{font-family:system-ui,sans-serif;margin:0;background:#0f172a;color:#e2e8f0}
              main{max-width:1000px;margin:auto;padding:20px}
              h1{margin:4px 0} .sub{color:#94a3b8;margin-bottom:18px}
              .card{background:#1e293b;border-radius:14px;padding:16px;margin:14px 0}
              input,select,button{font-size:16px;padding:10px;border-radius:9px;border:1px solid #475569}
              input,select{background:#0f172a;color:#e2e8f0}
              button{background:#2563eb;color:#fff;border:0;cursor:pointer;margin:4px 4px 4px 0}
              button.alt{background:#334155}
              .slots{display:grid;grid-template-columns:repeat(auto-fill,minmax(105px,1fr));gap:10px}
              .slot{border-radius:11px;padding:12px;text-align:center;background:#14532d;cursor:pointer;min-height:58px}
              .slot.full{background:#7f1d1d}
              .slot b{display:block;font-size:18px}.slot span{font-size:13px;color:#cbd5e1}
              #msg{min-height:22px;color:#93c5fd}
              li{margin:4px 0} .stats{display:flex;gap:22px;flex-wrap:wrap}
              a{color:#93c5fd}
            </style></head><body><main>
            <h1>ParkSmart</h1>
            <div class="sub">Concurrent smart parking simulator &middot; Java backend &middot;
            Bike &#8377;10/hr (6 slots) &middot; Car &#8377;30/hr (8) &middot; Truck &#8377;50/hr (2)</div>
            <div class="card">
              <input id="plate" placeholder="TN33AB1234" autocomplete="off">
              <select id="type"><option>CAR</option><option>BIKE</option><option>TRUCK</option></select>
              <button onclick="enter()">Enter (Gate A/B)</button>
              <button class="alt" onclick="rush()">Simulate rush</button>
              <div id="msg"></div>
            </div>
            <div class="card"><div class="stats">
              <div>Revenue: <b id="revenue">&#8377;0</b></div>
              <div>Completed exits: <b id="completed">0</b></div>
              <div>Waiting: <b id="waitingCount">0</b></div>
              <a href="/api/history">Download parking_history.csv</a>
            </div></div>
            <div class="card"><h3>Slots (tap an occupied slot to exit)</h3>
              <div class="slots" id="slots"></div></div>
            <div class="card">
              <input id="exitPlate" placeholder="Plate to exit" autocomplete="off">
              <input id="minutes" type="number" min="0" placeholder="Demo minutes (optional)">
              <button onclick="exitCar()">Calculate fee &amp; exit</button>
              <button class="alt" onclick="cancelWaiting()">Cancel waiting</button>
            </div>
            <div class="card"><h3>Waiting queue</h3><ul id="queue"></ul></div>
            <div class="card"><h3>Gate activity</h3><ul id="events"></ul></div>
            <script>
            async function call(url, body){
              const r = await fetch(url,{method:'POST',headers:{'Content-Type':'application/json'},
                body:JSON.stringify(body||{})});
              const d = await r.json();
              document.getElementById('msg').textContent = d.message || d.error || '';
              await refresh();
            }
            const val=id=>document.getElementById(id).value.trim();
            function enter(){call('/api/enter',{plate:val('plate'),type:val('type')});}
            function rush(){call('/api/rush',{});}
            function exitCar(){call('/api/exit',{plate:val('exitPlate'),minutes:val('minutes')});}
            function cancelWaiting(){call('/api/cancel',{plate:val('exitPlate')||val('plate')});}
            async function refresh(){
              const s = await (await fetch('/api/state')).json();
              document.getElementById('revenue').textContent = '\\u20B9'+s.revenue;
              document.getElementById('completed').textContent = s.completed;
              document.getElementById('waitingCount').textContent = s.waiting.length;
              document.getElementById('slots').innerHTML = s.slots.map(x=>
                `<div class="slot ${x.number?'full':''}" onclick="pick('${x.number||''}')">
                   <b>${x.id}</b><span>${x.type}<br>${x.number||'Free'}</span></div>`).join('');
              document.getElementById('queue').innerHTML =
                s.waiting.map(q=>`<li>${q.number} (${q.type})</li>`).join('') || '<li>Empty</li>';
              document.getElementById('events').innerHTML =
                s.events.slice(0,20).map(e=>`<li>${e}</li>`).join('');
            }
            function pick(n){ if(n) document.getElementById('exitPlate').value=n; }
            refresh(); setInterval(refresh, 4000);
            </script></main></body></html>
            """;
}
