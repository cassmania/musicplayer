package com.example.wifisync

/**
 * 문서정리함 방식: PC나 다른 폰의 인터넷 창(크롬·엣지·삼성 인터넷)에서 헤라 주소를 열면 보이는 올리기 화면.
 * 파일을 끌어다 놓거나 골라서 헤라로 보낸다. (코틀린 문자열 안이라 자바스크립트에 달러 기호를 쓰지 않았다)
 */
object HeraWebPage {
  private fun esc(s: String) =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

  fun html(deviceName: String): String =
    """
<!DOCTYPE html>
<html lang="ko">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>헤라 뮤직 플레이어 · 와이파이로 음악 넣기</title>
<style>
  :root { color-scheme: dark; }
  * { box-sizing: border-box; }
  body { margin: 0; font-family: -apple-system, "Segoe UI", "Malgun Gothic", "Apple SD Gothic Neo", sans-serif;
         background: linear-gradient(160deg, #0f2f63, #090d16 60%); color: #eef2ff; min-height: 100vh; }
  .wrap { max-width: 760px; margin: 0 auto; padding: 28px 18px 60px; }
  h1 { font-size: 22px; margin: 0 0 4px; }
  .sub { color: #9fb0d6; font-size: 14px; margin-bottom: 22px; }
  .card { background: rgba(255,255,255,.06); border: 1px solid rgba(255,255,255,.12); border-radius: 18px;
          padding: 18px; margin-bottom: 16px; backdrop-filter: blur(10px); }
  label { font-size: 14px; color: #c7d2fe; }
  input[type=text] { width: 100%; font-size: 26px; letter-spacing: 8px; text-align: center; padding: 10px; margin-top: 8px;
          border-radius: 12px; border: 1px solid rgba(255,255,255,.2); background: rgba(0,0,0,.3); color: #fff; }
  button { background: #3b82f6; color: #fff; border: 0; border-radius: 12px; padding: 12px 18px; font-size: 15px;
           font-weight: 600; cursor: pointer; }
  button:disabled { opacity: .45; cursor: default; }
  .row { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; margin-top: 12px; }
  #drop { border: 2px dashed rgba(147,197,253,.55); border-radius: 18px; padding: 38px 16px; text-align: center;
          color: #bfdbfe; transition: .15s; cursor: pointer; }
  #drop.over { background: rgba(59,130,246,.18); border-color: #93c5fd; }
  .item { display: flex; justify-content: space-between; gap: 10px; padding: 8px 0; border-bottom: 1px solid rgba(255,255,255,.07);
          font-size: 14px; }
  .item .name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .bar { height: 6px; background: rgba(255,255,255,.1); border-radius: 6px; overflow: hidden; margin-top: 10px; }
  .bar > div { height: 100%; width: 0; background: #60a5fa; transition: width .2s; }
  .ok { color: #86efac; } .bad { color: #fca5a5; } .muted { color: #94a3b8; }
  #msg { margin-top: 10px; font-size: 14px; min-height: 20px; }
</style>
</head>
<body>
<div class="wrap">
  <h1>헤라 뮤직 플레이어로 음악 넣기</h1>
  <div class="sub">받는 폰: <b>${esc(deviceName)}</b> · 같은 와이파이에 연결되어 있어야 합니다</div>

  <div class="card" id="pinCard">
    <label for="pin">헤라 화면에 보이는 6자리 PIN</label>
    <input id="pin" type="text" inputmode="numeric" maxlength="6" autocomplete="off">
    <div class="row"><button id="pinBtn">연결</button><span id="pinMsg" class="muted"></span></div>
  </div>

  <div class="card" id="upCard" style="display:none">
    <div id="drop">여기에 음악 파일을 끌어다 놓거나 <b>눌러서 고르세요</b><br><span class="muted">mp3 · flac · m4a · wav · ogg · opus 등, 여러 개 한 번에 가능</span></div>
    <input id="file" type="file" multiple accept="audio/*,.mp3,.flac,.m4a,.wav,.ogg,.opus,.aac" style="display:none">
    <div class="bar"><div id="bar"></div></div>
    <div id="msg" class="muted"></div>
    <div id="list"></div>
  </div>

  <div class="card">
    <b>헤라가 받은 기록</b>
    <div id="logs" class="muted" style="margin-top:8px">PIN을 넣으면 보입니다</div>
  </div>
</div>
<script>
(function () {
  var pin = sessionStorage.getItem('heraPin') || '';
  var queue = [];
  var busy = false;
  var done = 0, failed = 0, skipped = 0;
  var el = function (id) { return document.getElementById(id); };

  function b64(text) { return btoa(unescape(encodeURIComponent(text))); }

  function api(method, path, body, cb) {
    var x = new XMLHttpRequest();
    x.open(method, path);
    x.setRequestHeader('X-Hera-Pin', pin);
    if (body) x.setRequestHeader('Content-Type', 'application/json');
    x.onload = function () {
      var data = {};
      try { data = JSON.parse(x.responseText); } catch (e) {}
      cb(x.status, data);
    };
    x.onerror = function () { cb(0, { message: '헤라와 연결이 끊겼습니다(받기 화면이 켜져 있는지 확인)' }); };
    x.send(body ? JSON.stringify(body) : null);
  }

  function connect() {
    pin = el('pin').value.trim();
    api('POST', '/api/pin', null, function (code, data) {
      if (code === 200) {
        sessionStorage.setItem('heraPin', pin);
        el('pinCard').style.display = 'none';
        el('upCard').style.display = 'block';
        refreshLogs();
      } else {
        el('pinMsg').textContent = data.message || 'PIN이 맞지 않습니다';
        el('pinMsg').className = 'bad';
      }
    });
  }

  function addFiles(files) {
    for (var i = 0; i < files.length; i++) {
      var f = files[i];
      var row = document.createElement('div');
      row.className = 'item';
      row.innerHTML = '<span class="name"></span><span class="st muted">대기</span>';
      row.querySelector('.name').textContent = f.name;
      el('list').appendChild(row);
      queue.push({ file: f, row: row });
    }
    next();
  }

  function next() {
    if (busy) return;
    var job = queue.shift();
    if (!job) {
      el('msg').textContent = '끝: 받음 ' + done + ' · 이미 있음 ' + skipped + ' · 실패 ' + failed;
      el('bar').style.width = '100%';
      refreshLogs();
      return;
    }
    busy = true;
    var st = job.row.querySelector('.st');
    st.textContent = '보내는 중';
    var meta = { fileName: job.file.name, size: job.file.size };
    var x = new XMLHttpRequest();
    x.open('PUT', '/api/upload?name=' + encodeURIComponent(job.file.name));
    x.setRequestHeader('X-Hera-Pin', pin);
    x.setRequestHeader('X-Hera-Meta', b64(JSON.stringify(meta)));
    x.setRequestHeader('Content-Type', 'application/octet-stream');
    x.upload.onprogress = function (e) {
      if (e.lengthComputable) {
        var p = Math.round(e.loaded * 100 / e.total);
        el('bar').style.width = p + '%';
        el('msg').textContent = job.file.name + ' · ' + p + '%';
      }
    };
    x.onload = function () {
      var data = {};
      try { data = JSON.parse(x.responseText); } catch (e) {}
      if (x.status === 200 && data.ok) {
        if (data.duplicate) { skipped++; st.textContent = '이미 있음'; st.className = 'st muted'; }
        else { done++; st.textContent = '받음'; st.className = 'st ok'; }
      } else {
        failed++; st.textContent = data.message || ('실패 ' + x.status); st.className = 'st bad';
      }
      busy = false; next();
    };
    x.onerror = function () { failed++; st.textContent = '연결 끊김'; st.className = 'st bad'; busy = false; next(); };
    x.send(job.file);
  }

  function refreshLogs() {
    api('GET', '/api/status', null, function (code, data) {
      if (code !== 200) return;
      var box = el('logs');
      box.innerHTML = '';
      var head = document.createElement('div');
      head.textContent = '헤라의 곡 수: ' + (data.trackCount || 0) + '곡';
      box.appendChild(head);
      (data.logs || []).slice().reverse().forEach(function (l) {
        var d = document.createElement('div');
        d.className = l.ok ? 'ok' : 'bad';
        d.textContent = new Date(l.time).toLocaleTimeString() + '  ' + l.text;
        box.appendChild(d);
      });
    });
  }

  el('pinBtn').onclick = connect;
  el('pin').addEventListener('keydown', function (e) { if (e.key === 'Enter') connect(); });
  var drop = el('drop');
  drop.onclick = function () { el('file').click(); };
  el('file').onchange = function (e) { addFiles(e.target.files); e.target.value = ''; };
  drop.addEventListener('dragover', function (e) { e.preventDefault(); drop.className = 'over'; });
  drop.addEventListener('dragleave', function () { drop.className = ''; });
  drop.addEventListener('drop', function (e) { e.preventDefault(); drop.className = ''; addFiles(e.dataTransfer.files); });
  if (pin) { el('pin').value = pin; connect(); }
  setInterval(function () { if (pin && !busy) refreshLogs(); }, 5000);
})();
</script>
</body>
</html>
""".trimIndent()
}
