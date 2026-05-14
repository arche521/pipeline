package com.example.demo;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class ViewController {

    private final ViewService viewService;
    private final AuthClient authClient;

    public ViewController(ViewService viewService, AuthClient authClient) {
        this.viewService = viewService;
        this.authClient = authClient;
    }

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> index(HttpSession session) {
        if (!isAuthenticated(session)) {
            return redirect("/login");
        }

        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <title>Inference Control</title>

                  <script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.1/dist/chart.umd.min.js"></script>
                  <script src="https://cdn.jsdelivr.net/npm/chartjs-plugin-zoom@2.0.1/dist/chartjs-plugin-zoom.umd.min.js"></script>

                  <style>
                    body { font-family: Arial, sans-serif; margin: 40px; color: #202124; }
                    button { font: inherit; }
                    .topBar {
                      max-width: 980px;
                      display: flex;
                      justify-content: flex-end;
                      margin-bottom: 10px;
                    }
                    .logoutForm {
                      margin: 0;
                    }
                    .controls {
                      display: block;
                      max-width: 980px;
                      margin: 18px 0;
                    }
                    .tabs {
                      display: flex;
                      align-items: center;
                      gap: 14px;
                      margin-bottom: 12px;
                      padding: 6px 0 10px;
                      border-bottom: 1px solid #e1e7ef;
                    }
                    .modeOption {
                      display: inline-flex;
                      align-items: center;
                      gap: 6px;
                      color: #1f2937;
                      font-weight: 600;
                      cursor: pointer;
                    }
                    .modeOption input[type="radio"] {
                      accent-color: #1a73e8;
                    }
                    .tabPane {
                      display: none;
                      margin-top: 1cm;
                    }
                    .tabPane.active {
                      display: block;
                    }
                    .controlPanel {
                      border: 0;
                      border-radius: 0;
                      padding: 2px 0 8px;
                      background: transparent;
                      box-shadow: none;
                    }
                    .controlHeader {
                      font-size: 15px;
                      font-weight: 700;
                      margin-bottom: 12px;
                    }
                    .buttonGroup {
                      display: flex;
                      gap: 8px;
                      align-items: center;
                      flex-wrap: wrap;
                    }
                    .historyRange {
                      display: inline-flex;
                      align-items: center;
                      gap: 6px;
                      margin-left: 10px;
                      color: #4b5563;
                      font-size: 14px;
                    }
                    .historyRange input {
                      width: 150px;
                      padding: 7px 8px;
                      border: 1px solid #cfd8e3;
                      border-radius: 6px;
                      font: inherit;
                    }
                    .btn {
                      min-width: 96px;
                      border: 1px solid #dadce0;
                      border-radius: 6px;
                      padding: 9px 14px;
                      cursor: pointer;
                      background: #fff;
                      color: #202124;
                    }
                    .btn:hover:not(:disabled) {
                      background: #f8fafd;
                    }
                    .btn:disabled {
                      cursor: not-allowed;
                      opacity: 0.45;
                    }
                    .btnPrimary {
                      background: #1a73e8;
                      border-color: #1a73e8;
                      color: #fff;
                    }
                    .btnPrimary:hover:not(:disabled) {
                      background: #1765cc;
                    }
                    .btnDanger {
                      border-color: #d93025;
                      color: #d93025;
                    }
                    .btnDanger:hover:not(:disabled) {
                      background: #fce8e6;
                    }
                    .btnGhost {
                      min-width: auto;
                    }
                    #log { margin-top: 14px; white-space: pre; background: #f5f5f5; padding: 10px; height: 400px; max-width: 980px; width: 100%; overflow:auto; }
                    .chartWrap { margin: 14px 0; max-width: 980px; width: 100%; height: 280px; }
                    .chartTitle { max-width: 980px; margin-top: 18px; font-weight: 700; }
                    .xScrollWrap {
                      max-width: 980px;
                      margin-top: 8px;
                    }
                    .xScrollWrap input[type="range"] {
                      width: 100%;
                    }
                    canvas { width: 100% !important; height: 100% !important; display:block; }
                  </style>
                </head>
                <body>
                  <div class="topBar">
                    <form class="logoutForm" method="post" action="/logout">
                      <button class="btn btnGhost" type="submit">Logout</button>
                    </form>
                  </div>
                  <h2>Dashboard for Co-presence in XR</h2>

                  <div style="margin: 15px 0;">
                    <div style="display: flex; align-items: center; gap: 16px; margin-bottom: 8px;">
                      <label style="width: 90px;">Session ID</label>
                      <input id="sessionIdInput" type="text" style="width: 5cm; padding: 6px;" />

                      <label style="width: 80px;">Client ID</label>
                      <input id="clientIdInput" type="text" style="width: 5cm; padding: 6px;" />
                    </div>

                    <div style="display: flex; align-items: center; gap: 28px;">
                      <label style="width: 90px;">Room Name</label>
                      <input id="roomNameInput" type="text" style="width: 5cm; padding: 6px;" />
                    </div>
                  </div>

                  <div class="controls">
                    <div class="tabs">
                      <label class="modeOption">
                        <input type="radio" name="inferMode" value="realtime" checked onchange="setTab('realtime')" />
                        Realtime Inference
                      </label>
                      <label class="modeOption">
                        <input type="radio" name="inferMode" value="history" onchange="setTab('history')" />
                        History Inference
                      </label>
                    </div>

                    <div id="tabRealtimePane" class="tabPane active">
                      <div class="controlPanel">
                        <div class="buttonGroup">
                          <button id="startRealtimeBtn" class="btn btnPrimary" onclick="startInfer()">Start</button>
                          <button id="stopRealtimeBtn" class="btn btnDanger" onclick="stopInfer()" disabled>Stop</button>
                          <button class="btn" onclick="clearAll()">Clear</button>
                        </div>
                      </div>
                    </div>

                    <div id="tabHistoryPane" class="tabPane">
                      <div class="controlPanel">
                        <div class="buttonGroup">
                          <div class="historyRange">
                            <label for="historyFromInput">From:</label>
                            <input id="historyFromInput" type="text" value="" placeholder="yyyy-mm-dd hh:mm" />
                            <label for="historyToInput">To:</label>
                            <input id="historyToInput" type="text" value="" placeholder="yyyy-mm-dd hh:mm" />
                          </div>
                          <button id="startHistoryBtn" class="btn btnPrimary" onclick="startHistoryInfer()">Start</button>
                          <button id="stopHistoryBtn" class="btn btnDanger" onclick="stopHistoryInfer()" disabled>Stop</button>
                          <button class="btn" onclick="clearAll()">Clear</button>
                        </div>
                      </div>
                    </div>
                  </div>

                  <div class="chartTitle">Co-presence Score</div>
                  <div class="chartWrap">
                    <canvas id="scoreChart"></canvas>
                  </div>

                  <div class="chartTitle">Pose</div>
                  <div class="chartWrap">
                    <canvas id="poseChart"></canvas>
                  </div>

                  <div class="chartTitle">Speech</div>
                  <div class="chartWrap">
                    <canvas id="speechChart"></canvas>
                  </div>
                  <div style="font-size:12px; color:#666; margin-top:6px;">
                    Zoom: mouse wheel / pinch, Pan: Shift + drag
                  </div>
                  <div class="xScrollWrap">
                    <input id="xScroll" type="range" min="0" max="0" value="0" step="1" oninput="onXScrollChange(this.value)" />
                  </div>

                  <div id="log"></div>

                  <script>
                    let es = null;

                    const MAX_POINTS = 500;
                    const VIEW_WINDOW_WINS = 300;
                    const Y_WINDOW_POINTS = 120;
                    let scoreChart = null;
                    let poseChart = null;
                    let speechChart = null;
                    let activeTab = "realtime";
                    let runningMode = null; // "realtime" | "history" | null
                    const MAX_LOG_LINES = 1200;
                    let xScrollUserDragging = false;
                    const CLIENT_COLORS = [
                      "#1a73e8", "#d93025", "#188038", "#f9ab00", "#9334e6",
                      "#00acc1", "#e8710a", "#5f6368", "#c5221f", "#0b8043"
                    ];
                    const modeState = {
                      realtime: { logs: [], scoreByClient: {}, headXByClient: {}, speechByClient: {}, colorByClient: {}, autoFollow: true },
                      history: { logs: [], scoreByClient: {}, headXByClient: {}, speechByClient: {}, colorByClient: {}, autoFollow: true }
                    };

                    function initChart() {
                      const scoreCtx = document.getElementById("scoreChart");
                      scoreChart = new Chart(scoreCtx, {
                        type: "line",
                        data: {
                          datasets: [{
                            label: "Co-presence Score",
                            data: [],
                            yAxisID: "y",
                            borderWidth: 2,
                            pointRadius: 2,
                            pointHoverRadius: 5,
                            tension: 0.2
                          }]
                        },
                        options: {
                          responsive: true,
                          maintainAspectRatio: false,
                          parsing: false,
                          animation: false,
                          normalized: true,
                          scales: scoreScales(),
                          plugins: {
                            legend: { display: true },
                            tooltip: {
                              enabled: true,
                              callbacks: {
                                label: (ctx) => `score: ${ctx.parsed.y}`
                              }
                            },
                            zoom: zoomOptions()
                          }
                        }
                      });

                      const poseCtx = document.getElementById("poseChart");
                      poseChart = new Chart(poseCtx, {
                        type: "line",
                        data: {
                          datasets: [{
                            label: "headX",
                            data: [],
                            yAxisID: "y",
                            borderWidth: 2,
                            pointRadius: 1,
                            pointHoverRadius: 4,
                            tension: 0.2
                          }]
                        },
                        options: {
                          responsive: true,
                          maintainAspectRatio: false,
                          parsing: false,
                          animation: false,
                          normalized: true,
                          scales: poseScales(),
                          plugins: {
                            legend: { display: true },
                            tooltip: {
                              enabled: true,
                              callbacks: {
                                label: (ctx) => `headX: ${ctx.parsed.y}`
                              }
                            },
                            zoom: zoomOptions()
                          }
                        }
                      });

                      const speechCtx = document.getElementById("speechChart");
                      speechChart = new Chart(speechCtx, {
                        type: "line",
                        data: {
                          datasets: [{
                            label: "Speech",
                            data: [],
                            yAxisID: "y",
                            borderColor: "#d93025",
                            backgroundColor: "#d93025",
                            borderWidth: 2,
                            pointRadius: 0,
                            pointHoverRadius: 4,
                            stepped: true,
                            tension: 0
                          }]
                        },
                        options: {
                          responsive: true,
                          maintainAspectRatio: false,
                          parsing: false,
                          animation: false,
                          normalized: true,
                          scales: speechScales(),
                          plugins: {
                            legend: { display: true },
                            tooltip: {
                              enabled: true,
                              callbacks: {
                                label: (ctx) => `speech: ${ctx.parsed.y === 1 ? "ON" : "OFF"}`
                              }
                            },
                            zoom: zoomOptions()
                          }
                        }
                      });

                      const nowText = nowDateTimeText();
                      document.getElementById("historyFromInput").value = nowText;
                      document.getElementById("historyToInput").value = nowText;
                    }

                    window.addEventListener("load", initChart);

                    function nowDateTimeText() {
                      const d = new Date();
                      const yyyy = d.getFullYear();
                      const mm = String(d.getMonth() + 1).padStart(2, "0");
                      const dd = String(d.getDate()).padStart(2, "0");
                      const hh = String(d.getHours()).padStart(2, "0");
                      const mi = String(d.getMinutes()).padStart(2, "0");
                      return `${yyyy}-${mm}-${dd} ${hh}:${mi}`;
                    }

                    async function setTab(kind) {
                      const keepSessionId = document.getElementById("sessionIdInput").value;
                      const keepClientId = document.getElementById("clientIdInput").value;
                      const keepRoomName = document.getElementById("roomNameInput").value;
                      const keepFrom = document.getElementById("historyFromInput").value;
                      const keepTo = document.getElementById("historyToInput").value;

                      // 라디오 클릭 시: 실행 중인 작업이 있으면 먼저 완전히 중지
                      if (runningMode) {
                        await stopModeForSwitch(runningMode);
                      }

                      // 클릭 시점에 두 모드 모두 화면/데이터 초기화
                      clearModeState("realtime");
                      clearModeState("history");

                      activeTab = kind;
                      const realtimeActive = kind === "realtime";
                      document.getElementById("tabRealtimePane").classList.toggle("active", realtimeActive);
                      document.getElementById("tabHistoryPane").classList.toggle("active", !realtimeActive);

                      // 라디오 전환 시 입력값은 유지
                      document.getElementById("sessionIdInput").value = keepSessionId;
                      document.getElementById("clientIdInput").value = keepClientId;
                      document.getElementById("roomNameInput").value = keepRoomName;
                      document.getElementById("historyFromInput").value = keepFrom;
                      document.getElementById("historyToInput").value = keepTo;

                      renderActiveTabView();
                    }

                    function stopRunningBeforeSwitch(mode) {
                      const ids = getIds();
                      if (hasClientQuery(ids) || hasRoomQuery(ids)) {
                        const url = mode === "realtime"
                          ? "http://localhost:8091/api/v1/inference/realtime"
                          : "http://localhost:8091/api/v1/inference/history";
                        fetch(url, {
                          method: "DELETE",
                          headers: { "Content-Type": "application/json" },
                          body: JSON.stringify(inferenceRequestBody(ids))
                        }).catch(() => {});
                      }
                      setRunning(mode, false);
                      if (runningMode === mode) runningMode = null;
                      closeSse();
                    }

                    function stateOf(mode) {
                      return modeState[mode] || null;
                    }

                    function appendLog(mode, msg) {
                      const state = stateOf(mode);
                      if (!state) return;
                      state.logs.push(msg);
                      if (state.logs.length > MAX_LOG_LINES) {
                        state.logs.splice(0, state.logs.length - MAX_LOG_LINES);
                      }
                    }

                    function appendPoint(mode, p) {
                      const state = stateOf(mode);
                      if (!state || !p) return;

                      const clientId = p.clientId == null || p.clientId === "" ? "unknown" : String(p.clientId);
                      pushClientPoint(state.scoreByClient, clientId, { x: p.x, y: p.y });
                      if (p.headX != null) pushClientPoint(state.headXByClient, clientId, { x: p.x, y: p.headX });
                      if (p.speech != null) pushClientPoint(state.speechByClient, clientId, { x: p.x, y: p.speech });
                    }

                    function pushClientPoint(seriesMap, clientId, point) {
                      if (!seriesMap[clientId]) seriesMap[clientId] = [];
                      seriesMap[clientId].push(point);
                      if (seriesMap[clientId].length > MAX_POINTS) {
                        seriesMap[clientId].shift();
                      }
                    }

                    function clearModeState(mode) {
                      const state = stateOf(mode);
                      if (!state) return;
                      state.logs = [];
                      state.scoreByClient = {};
                      state.headXByClient = {};
                      state.speechByClient = {};
                      state.colorByClient = {};
                      state.autoFollow = true;
                    }

                    function renderMode(mode) {
                      const state = stateOf(mode);
                      if (!state || !scoreChart || !poseChart || !speechChart) return;

                      const el = document.getElementById("log");
                      el.textContent = state.logs.length ? state.logs.join("\\n") + "\\n" : "";
                      el.scrollTop = 0;

                      scoreChart.data.datasets = clientDatasets(state, state.scoreByClient, {
                        borderWidth: 2,
                        pointRadius: 2,
                        pointHoverRadius: 5,
                        tension: 0.2
                      });
                      poseChart.data.datasets = clientDatasets(state, state.headXByClient, {
                        borderWidth: 2,
                        pointRadius: 1,
                        pointHoverRadius: 4,
                        tension: 0.2
                      });
                      speechChart.data.datasets = clientDatasets(state, state.speechByClient, {
                        borderWidth: 2,
                        pointRadius: 0,
                        pointHoverRadius: 4,
                        stepped: true,
                        tension: 0
                      });

                      if (scoreChart.resetZoom) scoreChart.resetZoom();
                      if (poseChart.resetZoom) poseChart.resetZoom();
                      if (speechChart.resetZoom) speechChart.resetZoom();

                      delete scoreChart.options.scales.x.min;
                      delete scoreChart.options.scales.x.max;
                      delete scoreChart.options.scales.y.min;
                      delete scoreChart.options.scales.y.max;
                      delete poseChart.options.scales.x.min;
                      delete poseChart.options.scales.x.max;
                      delete poseChart.options.scales.y.min;
                      delete poseChart.options.scales.y.max;
                      delete speechChart.options.scales.x.min;
                      delete speechChart.options.scales.x.max;

                      const scoreData = allSeriesPoints(state.scoreByClient);
                      const headXData = allSeriesPoints(state.headXByClient);
                      if (scoreData.length > 0) {
                        const lastX = maxPointX(scoreData);
                        if (state.autoFollow) {
                          followX(scoreChart, lastX);
                          followX(poseChart, lastX);
                          followX(speechChart, lastX);
                        }
                        fitYAxis(scoreChart, scoreData, 1);
                      }
                      if (headXData.length > 0) {
                        fitYAxis(poseChart, headXData, 0.001);
                      }

                      refreshXScrollFromData(scoreData);
                      scoreChart.update("none");
                      poseChart.update("none");
                      speechChart.update("none");
                    }

                    function renderActiveTabView() {
                      renderMode(activeTab);
                    }

                    function clientDatasets(state, seriesMap, style) {
                      return Object.keys(seriesMap)
                        .sort(compareClientIds)
                        .map(clientId => {
                          const color = colorForClient(state, clientId);
                          return {
                            label: `client=${clientId}`,
                            data: seriesMap[clientId].map(pt => ({ x: pt.x, y: pt.y })),
                            yAxisID: "y",
                            borderColor: color,
                            backgroundColor: color,
                            ...style
                          };
                        });
                    }

                    function colorForClient(state, clientId) {
                      if (!state.colorByClient[clientId]) {
                        state.colorByClient[clientId] = CLIENT_COLORS[clientColorIndex(clientId)];
                      }
                      return state.colorByClient[clientId];
                    }

                    function clientColorIndex(clientId) {
                      const n = Number(clientId);
                      if (Number.isInteger(n) && n >= 0) return n % CLIENT_COLORS.length;

                      let hash = 0;
                      const s = String(clientId);
                      for (let i = 0; i < s.length; i++) {
                        hash = ((hash << 5) - hash + s.charCodeAt(i)) | 0;
                      }
                      return Math.abs(hash) % CLIENT_COLORS.length;
                    }

                    function compareClientIds(a, b) {
                      const na = Number(a);
                      const nb = Number(b);
                      if (!Number.isNaN(na) && !Number.isNaN(nb)) return na - nb;
                      return String(a).localeCompare(String(b));
                    }

                    function allSeriesPoints(seriesMap) {
                      return Object.values(seriesMap).flat();
                    }

                    function maxPointX(points) {
                      return points.reduce((max, pt) => Math.max(max, pt.x), points[0].x);
                    }

                    function scoreScales() {
                      return {
                        x: {
                          type: "linear",
                          title: { display: true, text: "WinEndTick" }
                        },
                        y: {
                          title: { display: true, text: "Score" }
                        }
                      };
                    }

                    function poseScales() {
                      return {
                        x: {
                          type: "linear",
                          title: { display: true, text: "WinEndTick" }
                        },
                        y: {
                          title: { display: true, text: "headX" }
                        }
                      };
                    }

                    function speechScales() {
                      return {
                        x: {
                          type: "linear",
                          title: { display: true, text: "WinEndTick" }
                        },
                        y: {
                          min: -0.1,
                          max: 1.1,
                          title: { display: true, text: "Speech" },
                          ticks: {
                            stepSize: 1,
                            callback: (value) => value === 1 ? "ON" : (value === 0 ? "OFF" : "")
                          }
                        }
                      };
                    }

                    function zoomOptions() {
                      return {
                        pan: {
                          enabled: true,
                          mode: "x",
                          modifierKey: "shift"
                        },
                        zoom: {
                          wheel: { enabled: true },
                          pinch: { enabled: true },
                          mode: "x"
                        }
                      };
                    }

                    function followX(chart, x) {
                      chart.options.scales.x.min = x - VIEW_WINDOW_WINS;
                      chart.options.scales.x.max = x;
                    }

                    function refreshXScrollFromData(scoreData) {
                      const slider = document.getElementById("xScroll");
                      if (!slider) return;
                      if (!scoreData || scoreData.length === 0) {
                        slider.min = 0;
                        slider.max = 0;
                        slider.value = 0;
                        return;
                      }

                      const minX = scoreData.reduce((min, pt) => Math.min(min, pt.x), scoreData[0].x);
                      const maxX = scoreData.reduce((max, pt) => Math.max(max, pt.x), scoreData[0].x);
                      slider.min = String(minX);
                      slider.max = String(maxX);

                      const state = stateOf(activeTab);
                      if (state && state.autoFollow && !xScrollUserDragging) {
                        slider.value = String(maxX);
                      } else if (Number(slider.value) < minX) {
                        slider.value = String(minX);
                      } else if (Number(slider.value) > maxX) {
                        slider.value = String(maxX);
                      }
                    }

                    function onXScrollChange(rawValue) {
                      if (!scoreChart || !poseChart || !speechChart) return;
                      const v = Number(rawValue);
                      if (Number.isNaN(v)) return;
                      const state = stateOf(activeTab);
                      if (!state) return;

                      xScrollUserDragging = true;
                      state.autoFollow = false;
                      followX(scoreChart, v);
                      followX(poseChart, v);
                      followX(speechChart, v);
                      scoreChart.update("none");
                      poseChart.update("none");
                      speechChart.update("none");
                      xScrollUserDragging = false;
                    }

                    function fitYAxis(chart, data, fallbackPad) {
                      const recent = data.slice(-Y_WINDOW_POINTS);
                      if (recent.length === 0) return;

                      let minY = Infinity;
                      let maxY = -Infinity;

                      for (const pt of recent) {
                        if (pt.y < minY) minY = pt.y;
                        if (pt.y > maxY) maxY = pt.y;
                      }

                      const pad = (maxY - minY) * 0.05 || fallbackPad;
                      chart.options.scales.y.min = minY - pad;
                      chart.options.scales.y.max = maxY + pad;
                    }

                    function speechStateToValue(state) {
                      if (!state) return null;

                      const normalized = String(state).trim().toLowerCase();
                      if (normalized === "inspeech" || normalized === "on" || normalized === "true" || normalized === "1") {
                        return 1;
                      }
                      if (normalized === "silent" || normalized === "off" || normalized === "false" || normalized === "0") {
                        return 0;
                      }

                      return null;
                    }

                    function formatTs(ts) {
                      const d = new Date(Number(ts));

                      const yyyy = d.getFullYear();
                      const mm = d.getMonth() + 1;
                      const dd = d.getDate();

                      const hh = String(d.getHours()).padStart(2, "0");
                      const mi = String(d.getMinutes()).padStart(2, "0");
                      const ss = String(d.getSeconds()).padStart(2, "0");

                      return `${yyyy}-${mm}-${dd} ${hh}:${mi}:${ss}`;
                    }

                    function parseKeyValueLine(line) {
                      const result = {};

                      let body = line;
                      if (body.startsWith("[INFER]")) {
                        body = body.substring(7).trim();
                      }

                      const parts = body.split(",");
                      for (const part of parts) {
                        const item = part.trim();
                        const eq = item.indexOf("=");
                        if (eq < 0) continue;

                        const key = item.substring(0, eq).trim();
                        const value = item.substring(eq + 1).trim();
                        result[key] = value;
                      }

                      return result;
                    }

                    function parseInferLine(line) {
                      const obj = parseKeyValueLine(line);

                      if (obj.score == null || obj.winEndTick == null) {
                        console.log("NO PARSE:", line);
                        return null;
                      }

                      const score = parseFloat(obj.score);
                      const winEndTick = parseInt(obj.winEndTick, 10);
                      const headX = obj.headX == null || obj.headX === "" ? null : parseFloat(obj.headX);

                      if (Number.isNaN(score) || Number.isNaN(winEndTick)) {
                        console.log("INVALID NUMBER:", line);
                        return null;
                      }

                      return {
                        clientId: obj.clientId ?? "",
                        x: winEndTick,
                        y: score,
                        headX: Number.isNaN(headX) ? null : headX,
                        speech: speechStateToValue(obj.state ?? obj.speechState)
                      };
                    }

                    function modeFromInferLine(line) {
                      const obj = parseKeyValueLine(line);
                      const source = (obj.source ?? "").trim().toLowerCase();
                      if (source === "kafka") return "realtime";
                      if (source === "db" || source === "history") return "history";
                      return null;
                    }

                    function makePrettyInferLine(line) {
                      const obj = parseKeyValueLine(line);

                      if (!obj.timestamp) return line;

                      let prettyTs = obj.timestamp;
                      if (!Number.isNaN(Number(obj.timestamp))) {
                        prettyTs = formatTs(obj.timestamp);
                      }

                      let s = "[INFER] ";
                      s += `score=${obj.score ?? ""}`;
                      s += `, timestamp=${prettyTs}`;
                      s += `, sessionId=${obj.sessionId ?? ""}`;
                      s += `, roomName=${obj.roomName ?? ""}`;
                      s += `, clientId=${obj.clientId ?? ""}`;
                      s += `, winEndTick=${obj.winEndTick ?? ""}`;
                      s += `, headX=${obj.headX ?? ""}`;
                      s += `, state=${obj.state ?? obj.speechState ?? ""}`;

                      return s;
                    }

                    function getIds() {
                      const sessionId = document.getElementById("sessionIdInput").value.trim();
                      const clientId = document.getElementById("clientIdInput").value.trim();
                      const roomName = document.getElementById("roomNameInput").value.trim();
                      return { sessionId, clientId, roomName };
                    }

                    function hasClientQuery(ids) {
                      return Boolean(ids.sessionId && ids.clientId);
                    }

                    function hasRoomQuery(ids) {
                      return !ids.sessionId && Boolean(ids.roomName);
                    }

                    function queryLabel(ids) {
                      if (hasRoomQuery(ids)) return `roomName=${ids.roomName}`;
                      return `sessionId=${ids.sessionId}, clientId=${ids.clientId}`;
                    }

                    function inferenceRequestBody(ids) {
                      if (hasRoomQuery(ids)) return { roomName: ids.roomName };
                      return { sessionId: ids.sessionId, clientId: ids.clientId };
                    }

                    function inferenceSseUrl(ids) {
                      if (hasRoomQuery(ids)) {
                        return `/infer/result/subscribe?roomName=${encodeURIComponent(ids.roomName)}`;
                      }
                      return `/infer/result/subscribe?sessionId=${encodeURIComponent(ids.sessionId)}&clientId=${encodeURIComponent(ids.clientId)}`;
                    }

                    function toUtcIso(raw) {
                      if (!raw) return null;
                      const normalized = raw.trim().replace(" ", "T");
                      const d = new Date(normalized);
                      if (Number.isNaN(d.getTime())) {
                        return null;
                      }
                      return d.toISOString();
                    }

                    function ensureSse() {
                      const ids = getIds();

                      if (!hasClientQuery(ids) && !hasRoomQuery(ids)) {
                        appendLog(activeTab, "[ERROR] Please enter Session ID and Client ID, or leave Session ID blank and enter Room Name.");
                        renderActiveTabView();
                        return false;
                      }

                      if (es) return true;

                      es = new EventSource(inferenceSseUrl(ids));

                      es.addEventListener("message", (e) => {
                        if (!runningMode) return;
                        const mode = runningMode;
                        appendLog(mode, "[MSG] " + e.data);
                        const p = parseInferLine(e.data);
                        appendPoint(mode, p);
                        if (activeTab === mode) renderActiveTabView();
                      });

                      es.addEventListener("progress", (e) => {
                        let mode = modeFromInferLine(e.data);
                        if (!mode) mode = runningMode;
                        if (!mode) return;
                        const line = e.data;

                        appendLog(mode, "-- " + makePrettyInferLine(line));

                        const p = parseInferLine(line);
                        appendPoint(mode, p);
                        if (activeTab === mode) renderActiveTabView();
                      });

                      es.addEventListener("done", (e) => {
                        const mode = runningMode || activeTab;
                        appendLog(mode, "[DONE] " + e.data);
                        if (activeTab === mode) renderActiveTabView();
                      });

                      es.addEventListener("error", () => {
                        const mode = runningMode || activeTab;
                        appendLog(mode, "[ERROR] SSE error");
                        if (activeTab === mode) renderActiveTabView();
                      });
                      es.onerror = () => {
                        const mode = runningMode || activeTab;
                        appendLog(mode, "[SSE] disconnected?");
                        if (activeTab === mode) renderActiveTabView();
                      };

                      appendLog(activeTab, "[SSE] connected (" + queryLabel(ids) + ")");
                      renderActiveTabView();
                      return true;
                    }

                    function closeSse() {
                      if (!es) return;
                      const ids = getIds();
                      es.close();
                      es = null;
                      const mode = runningMode || activeTab;
                      appendLog(mode, "[SSE] closed (" + queryLabel(ids) + ")");
                      if (activeTab === mode) renderActiveTabView();
                    }

                    function resetChart() {
                      resetOneChart(scoreChart);
                      resetOneChart(poseChart);
                      resetOneChart(speechChart, true);
                    }

                    function setRunning(kind, running) {
                      const startBtn = document.getElementById(kind === "history" ? "startHistoryBtn" : "startRealtimeBtn");
                      const stopBtn = document.getElementById(kind === "history" ? "stopHistoryBtn" : "stopRealtimeBtn");
                      if (!startBtn || !stopBtn) return;

                      startBtn.disabled = running;
                      stopBtn.disabled = !running;
                    }

                    function resetOneChart(chart, keepYBounds = false) {
                      if (!chart) return;

                      for (const dataset of chart.data.datasets) {
                        dataset.data = [];
                      }
                      if (chart.resetZoom) chart.resetZoom();

                      delete chart.options.scales.x.min;
                      delete chart.options.scales.x.max;
                      if (!keepYBounds) {
                        delete chart.options.scales.y.min;
                        delete chart.options.scales.y.max;
                      }

                      chart.update("none");
                    }

                    async function stopModeForSwitch(mode) {
                      const ids = getIds();
                      if (hasClientQuery(ids) || hasRoomQuery(ids)) {
                        const url = mode === "realtime"
                          ? "http://localhost:8091/api/v1/inference/realtime"
                          : "http://localhost:8091/api/v1/inference/history";
                        try {
                          await fetch(url, {
                            method: "DELETE",
                            headers: { "Content-Type": "application/json" },
                            body: JSON.stringify(inferenceRequestBody(ids))
                          });
                        } catch (_) {
                        }
                      }

                      setRunning(mode, false);
                      if (runningMode === mode) runningMode = null;
                      closeSse();
                      clearModeState(mode);
                    }

                    async function startInfer() {
                      if (runningMode && runningMode !== "realtime") {
                        await stopModeForSwitch("history");
                      }
                      clearModeState("history");
                      clearModeState("realtime");
                      if (activeTab === "realtime") renderActiveTabView();
                      if (!ensureSse()) return;
                      runningMode = "realtime";

                      const ids = getIds();

                      fetch("http://localhost:8091/api/v1/inference/realtime", {
                        method: "POST",
                        headers: { "Content-Type": "application/json" },
                        body: JSON.stringify(inferenceRequestBody(ids))
                      })
                      .then(res => res.text())
                      .then(txt => {
                        appendLog("realtime", "[START] " + txt);
                        if (activeTab === "realtime") renderActiveTabView();
                        setRunning("realtime", true);
                      })
                      .catch(err => {
                        appendLog("realtime", "[START][ERROR] " + err);
                        if (activeTab === "realtime") renderActiveTabView();
                        setRunning("realtime", false);
                      });
                    }

                    function stopInfer() {
                      const ids = getIds();

                      if (!hasClientQuery(ids) && !hasRoomQuery(ids)) {
                        appendLog("realtime", "[ERROR] Please enter Room Name, or Session ID and Client ID.");
                        if (activeTab === "realtime") renderActiveTabView();
                        closeSse();
                        return;
                      }

                      fetch("http://localhost:8091/api/v1/inference/realtime", {
                        method: "DELETE",
                        headers: { "Content-Type": "application/json" },
                        body: JSON.stringify(inferenceRequestBody(ids))
                      })
                      .then(res => res.text())
                      .then(txt => {
                        appendLog("realtime", "[STOP] " + txt);
                        if (activeTab === "realtime") renderActiveTabView();
                        setRunning("realtime", false);
                      })
                      .catch(err => {
                        appendLog("realtime", "[STOP][ERROR] " + err);
                        if (activeTab === "realtime") renderActiveTabView();
                      })
                      .finally(() => {
                        setRunning("realtime", false);
                        if (runningMode === "realtime") runningMode = null;
                        closeSse();
                      });
                    }

                    async function startHistoryInfer() {
                      if (runningMode && runningMode !== "history") {
                        await stopModeForSwitch("realtime");
                      }
                      clearModeState("realtime");
                      clearModeState("history");
                      if (activeTab === "history") renderActiveTabView();
                      if (!ensureSse()) return;
                      runningMode = "history";

                      const ids = getIds();
                      const fromInput = document.getElementById("historyFromInput").value.trim();
                      const toInput = document.getElementById("historyToInput").value.trim();
                      const fromUtc = toUtcIso(fromInput);
                      const toUtc = toUtcIso(toInput);

                      if (!fromUtc || !toUtc) {
                        appendLog("history", "[HISTORY START][ERROR] invalid From/To format. use yyyy-mm-dd hh:mm");
                        if (activeTab === "history") renderActiveTabView();
                        setRunning("history", false);
                        return;
                      }

                      fetch("http://localhost:8091/api/v1/inference/history", {
                        method: "POST",
                        headers: { "Content-Type": "application/json" },
                        body: JSON.stringify({
                          ...inferenceRequestBody(ids),
                          fromUtc,
                          toUtc
                        })
                      })
                      .then(res => res.text())
                      .then(txt => {
                        appendLog("history", "[HISTORY START] " + txt);
                        if (activeTab === "history") renderActiveTabView();
                        setRunning("history", true);
                      })
                      .catch(err => {
                        appendLog("history", "[HISTORY START][ERROR] " + err);
                        if (activeTab === "history") renderActiveTabView();
                        setRunning("history", false);
                      });
                    }

                    function stopHistoryInfer() {
                      const ids = getIds();

                      if (!hasClientQuery(ids) && !hasRoomQuery(ids)) {
                        appendLog("history", "[ERROR] Please enter Room Name, or Session ID and Client ID.");
                        if (activeTab === "history") renderActiveTabView();
                        closeSse();
                        return;
                      }

                      fetch("http://localhost:8091/api/v1/inference/history", {
                        method: "DELETE",
                        headers: { "Content-Type": "application/json" },
                        body: JSON.stringify(inferenceRequestBody(ids))
                      })
                      .then(res => res.text())
                      .then(txt => {
                        appendLog("history", "[HISTORY STOP] " + txt);
                        if (activeTab === "history") renderActiveTabView();
                        setRunning("history", false);
                      })
                      .catch(err => {
                        appendLog("history", "[HISTORY STOP][ERROR] " + err);
                        if (activeTab === "history") renderActiveTabView();
                      })
                      .finally(() => {
                        setRunning("history", false);
                        if (runningMode === "history") runningMode = null;
                        closeSse();
                      });
                    }

                    function clearAll() {
                      clearModeState("realtime");
                      clearModeState("history");
                      document.getElementById("sessionIdInput").value = "";
                      document.getElementById("clientIdInput").value = "";
                      document.getElementById("roomNameInput").value = "";
                      const nowText = nowDateTimeText();
                      document.getElementById("historyFromInput").value = nowText;
                      document.getElementById("historyToInput").value = nowText;
                      runningMode = null;
                      renderActiveTabView();
                    }
                  </script>
                </body>
                </html>
                """;

        return ResponseEntity.ok(html);
    }

    @GetMapping(value = "/login", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> loginPage(HttpSession session) {
        if (isAuthenticated(session)) {
            return redirect("/");
        }
        return ResponseEntity.ok(loginHtml(null, ""));
    }

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE, produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> loginSubmit(
            @RequestParam String username,
            @RequestParam String password,
            HttpSession session
    ) {
        return authClient.login(username, password)
                .map(result -> {
                    session.setAttribute("authToken", result.token());
                    session.setAttribute("authUsername", result.username());
                    session.setAttribute("authDisplayName", result.displayName());
                    return redirect("/");
                })
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.TEXT_HTML)
                        .body(loginHtml("Invalid email or password", username)));
    }

    @PostMapping("/logout")
    public ResponseEntity<String> logout(HttpSession session) {
        viewService.closeAllForBrowserSession(session.getId());
        session.invalidate();
        return redirect("/login");
    }

    @GetMapping(value = "/infer/result/subscribe", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> subscribe(
            @RequestParam(required = false) String sessionId,
            @RequestParam(required = false) String clientId,
            @RequestParam(required = false) String roomName,
            HttpSession session
    ) {
        if (!isAuthenticated(session)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(viewService.subscribe(sessionId, clientId, roomName, session.getId()));
    }


    @PostMapping(
            value = {"/api/v1/inference/result", "/infer/result/event"},
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<Void> ingestEvent(@RequestBody InferEvent event) {
        viewService.publish(event);
        return ResponseEntity.ok().build();
    }

    public record InferEvent(String sessionId, String clientId, String roomName, String type, String message) {}


    private boolean isAuthenticated(HttpSession session) {
        Object token = session.getAttribute("authToken");
        return (token instanceof String tokenValue) && authClient.validate(tokenValue);
    }

    private static ResponseEntity<String> redirect(String location) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, location)
                .build();
    }

    private static String loginHtml(String error, String username) {
        String errorBlock = (error == null || error.isBlank())
                ? ""
                : "<div style=\"margin-bottom:12px;color:#b3261e;\">" + escapeHtml(error) + "</div>";
        String safeUsername = escapeHtml(username == null ? "" : username);
        return """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <title>Login</title>
                  <style>
                    body { font-family: Arial, sans-serif; margin: 0; min-height: 100vh; display: grid; place-items: center; background: #f6f8fb; }
                    .box { width: min(360px, calc(100vw - 40px)); padding: 24px; background: #fff; border: 1px solid #dce3ec; border-radius: 8px; }
                    h1 { margin: 0 0 16px; font-size: 22px; }
                    label { display: block; margin: 10px 0 6px; font-weight: 700; font-size: 14px; }
                    input { width: 100%; box-sizing: border-box; padding: 9px 10px; border: 1px solid #cfd8e3; border-radius: 6px; }
                    button { margin-top: 14px; width: 100%; padding: 10px; border: 1px solid #1a73e8; border-radius: 6px; background: #1a73e8; color: #fff; cursor: pointer; }
                  </style>
                </head>
                <body>
                  <form class="box" method="post" action="/login">
                    <h1>Inference Login</h1>
                    __ERROR__
                    <label for="username">Email</label>
                    <input id="username" name="username" value="__USERNAME__" autocomplete="username" autofocus />
                    <label for="password">Password</label>
                    <input id="password" name="password" type="password" autocomplete="current-password" />
                    <button type="submit">Login</button>
                  </form>
                </body>
                </html>
                """.replace("__ERROR__", errorBlock).replace("__USERNAME__", safeUsername);
    }

    private static String escapeHtml(String input) {
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
