package com.example.workspace

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.toolkits.ToolkitCoreLogic
import java.io.File

data class WorkspaceFileInfo(
    val relativePath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isHtmlGame: Boolean,
)

/**
 * Sandboxed Model Workspace & Safe Code Execution Engine.
 * - Zero broad storage permissions needed (stores inside `context.filesDir/aurora_workspace`).
 * - Strict canonical-path traversal guard.
 * - Creates, reads, edits, lists, deletes, and shares files or full-fledged HTML5 games.
 * - Includes playable starter templates (Neon Snake, Star Blaster, Aurora 2048).
 */
object WorkspaceSandbox {

    const val WORKSPACE_DIR_NAME = "aurora_workspace"

    fun rootDir(context: Context): File =
        File(context.filesDir, WORKSPACE_DIR_NAME).apply { mkdirs() }

    /** Resolves a safe relative path strictly inside [root]. Rejects `../` traversal. */
    fun safeResolve(root: File, rawPath: String): File? {
        val clean = rawPath.trim().replace('\\', '/').trimStart('/')
        if (clean.isEmpty() || clean.contains("..")) return null
        val target = File(root, clean)
        val rootCanon = runCatching { root.canonicalPath }.getOrNull() ?: return null
        val targetCanon = runCatching { target.canonicalPath }.getOrNull() ?: return null
        return if (targetCanon == rootCanon || targetCanon.startsWith(rootCanon + File.separator)) target else null
    }

    fun writeFile(context: Context, path: String, content: String, append: Boolean = false): Result<File> =
        runCatching {
            val file = safeResolve(rootDir(context), path)
                ?: error("Invalid or unsafe path '$path'. Use relative paths like 'games/snake.html'.")
            file.parentFile?.mkdirs()
            if (append && file.exists()) file.appendText(content, Charsets.UTF_8)
            else file.writeText(content, Charsets.UTF_8)
            file
        }

    fun readFile(context: Context, path: String): Result<String> =
        runCatching {
            val file = safeResolve(rootDir(context), path)
                ?: error("Invalid path '$path'.")
            if (!file.exists() || !file.isFile) error("File '$path' not found.")
            file.readText(Charsets.UTF_8)
        }

    fun deleteFile(context: Context, path: String): Boolean {
        val file = safeResolve(rootDir(context), path) ?: return false
        return if (file.exists()) file.deleteRecursively() else false
    }

    fun listFiles(context: Context, subDir: String = ""): List<WorkspaceFileInfo> {
        val root = rootDir(context)
        val base = if (subDir.isBlank()) root else safeResolve(root, subDir) ?: return emptyList()
        if (!base.exists()) return emptyList()
        return base.walkTopDown()
            .filter { it.isFile }
            .map { f ->
                val rel = f.relativeTo(root).path.replace('\\', '/')
                WorkspaceFileInfo(
                    relativePath = rel,
                    sizeBytes = f.length(),
                    lastModifiedMs = f.lastModified(),
                    isHtmlGame = rel.endsWith(".html", ignoreCase = true) || rel.endsWith(".htm", ignoreCase = true),
                )
            }
            .sortedByDescending { it.lastModifiedMs }
            .toList()
    }

    /** Executes safe non-binary code checks / math / JSON / HTML validation without dynamic `.dex` loading. */
    fun executeSafeSnippet(language: String, code: String): String {
        val lang = language.trim().lowercase()
        return when (lang) {
            "math", "calc", "expr" -> {
                val res = ToolkitCoreLogic.evalMath(code)
                if (res.isNaN()) "Math evaluation error for: $code" else "Result: $res"
            }
            "json" -> ToolkitCoreLogic.transformText("json_pretty", code)
            "csv" -> ToolkitCoreLogic.analyzeNumbers(code)
            "html", "js", "javascript", "game", "web" -> {
                val hasScript = code.contains("<script", ignoreCase = true) || lang == "js" || lang == "javascript"
                val hasCanvas = code.contains("<canvas", ignoreCase = true)
                val openBraces = code.count { it == '{' }
                val closeBraces = code.count { it == '}' }
                val braceWarning = if (openBraces != closeBraces) " | WARNING: Unbalanced braces ({=$openBraces, }=$closeBraces)" else " | Syntax braces balanced"
                "Ready to run live in Aurora Game Player (${code.length} chars, script=$hasScript, canvas=$hasCanvas)$braceWarning"
            }
            else -> "Saved snippet (${lang.ifBlank { "text" }}, ${code.length} chars). HTML/JS apps run live in the in-app Game Player; math/json/csv run inline."
        }
    }

    fun shareWorkspaceFile(context: Context, relativePath: String): Boolean = runCatching {
        val file = safeResolve(rootDir(context), relativePath) ?: return false
        if (!file.exists()) return false
        val text = file.readText(Charsets.UTF_8)
        val mime = if (relativePath.endsWith(".html", true)) "text/html" else "text/plain"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_SUBJECT, relativePath.substringAfterLast('/'))
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share $relativePath").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    /** Ensures users always have playable full-fledged games right out of the box if none exist yet. */
    fun buildStarterGameHtml(genre: String, title: String = "Aurora Game"): String {
        val cleanTitle = title.replace("<", "").replace(">", "")
        return when (genre.trim().lowercase()) {
            "shooter", "space", "arcade" -> SPACE_BLASTER_HTML.replace("__TITLE__", cleanTitle)
            "2048", "puzzle" -> PUZZLE_2048_HTML.replace("__TITLE__", cleanTitle)
            else -> NEON_SNAKE_HTML.replace("__TITLE__", cleanTitle)
        }
    }

    private const val NEON_SNAKE_HTML = """<!doctype html>
<html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
<title>__TITLE__</title>
<style>
  *{box-sizing:border-box;margin:0;padding:0;touch-action:none;user-select:none}
  body{background:radial-gradient(circle at top,#0E234E,#05070E 70%);color:#F0F6FC;font-family:system-ui,sans-serif;height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:12px}
  h2{font-size:20px;color:#00D4FF;letter-spacing:1px}
  .hud{display:flex;gap:18px;font-size:14px;color:#CBD5E1}
  canvas{background:#070B18;border:2px solid rgba(0,212,255,.45);border-radius:18px;box-shadow:0 0 36px rgba(0,212,255,.2)}
  .pad{display:grid;grid-template-columns:repeat(3,64px);grid-template-rows:repeat(2,56px);gap:8px;margin-top:4px}
  button{background:rgba(19,59,112,.65);border:1px solid rgba(0,212,255,.4);color:#fff;border-radius:14px;font-size:20px;font-weight:700}
  button:active{background:#00D4FF;color:#05070E}
</style></head>
<body>
<h2>__TITLE__</h2>
<div class="hud"><div>Score: <b id="s">0</b></div><div>Best: <b id="b">0</b></div></div>
<canvas id="c" width="320" height="320"></canvas>
<div class="pad">
  <div></div><button onclick="setDir(0,-1)">▲</button><div></div>
  <button onclick="setDir(-1,0)">◀</button><button onclick="setDir(0,1)">▼</button><button onclick="setDir(1,0)">▶</button>
</div>
<script>
const c=document.getElementById('c'),x=c.getContext('2d'),G=16,S=20;
let snake,dir,food,score,best=+(localStorage.getItem('aurora_snake_best')||0),alive=true;
document.getElementById('b').textContent=best;
function beep(f,d=0.07){try{const a=new (window.AudioContext||window.webkitAudioContext)(),o=a.createOscillator(),g=a.createGain();o.frequency.value=f;o.connect(g);g.connect(a.destination);g.gain.value=.08;o.start();o.stop(a.currentTime+d);}catch(e){}}
function reset(){snake=[{x:8,y:8},{x:7,y:8},{x:6,y:8}];dir={x:1,y:0};score=0;alive=true;spawn();document.getElementById('s').textContent=0;}
function spawn(){food={x:Math.floor(Math.random()*G),y:Math.floor(Math.random()*G)};}
function setDir(dx,dy){if(dx===-dir.x&&dy===-dir.y)return;if(!alive){reset();return;}dir={x:dx,y:dy};}
window.addEventListener('keydown',e=>{if(e.key==='ArrowUp')setDir(0,-1);if(e.key==='ArrowDown')setDir(0,1);if(e.key==='ArrowLeft')setDir(-1,0);if(e.key==='ArrowRight')setDir(1,0);});
function tick(){
  if(alive){
    const h={x:(snake[0].x+dir.x+G)%G,y:(snake[0].y+dir.y+G)%G};
    if(snake.some(s=>s.x===h.x&&s.y===h.y)){alive=false;beep(140,.22);}
    else{snake.unshift(h);if(h.x===food.x&&h.y===food.y){score++;beep(680);if(score>best){best=score;localStorage.setItem('aurora_snake_best',best);document.getElementById('b').textContent=best;}document.getElementById('s').textContent=score;spawn();}else snake.pop();}
  }
  x.clearRect(0,0,c.width,c.height);
  x.fillStyle='#10B981';x.beginPath();x.arc(food.x*S+10,food.y*S+10,7,0,Math.PI*2);x.fill();
  snake.forEach((s,i)=>{x.fillStyle=i===0?'#00D4FF':'#7C3AED';x.fillRect(s.x*S+2,s.y*S+2,S-4,S-4);});
  if(!alive){x.fillStyle='rgba(5,7,14,.72)';x.fillRect(0,0,320,320);x.fillStyle='#fff';x.font='bold 22px system-ui';x.textAlign='center';x.fillText('Game Over — Tap Arrow',160,165);}
}
reset();setInterval(tick,130);
</script></body></html>"""

    private const val SPACE_BLASTER_HTML = """<!doctype html>
<html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
<title>__TITLE__</title>
<style>
  *{margin:0;padding:0;box-sizing:border-box;touch-action:none;user-select:none}
  body{background:#05070E;color:#F0F6FC;font-family:system-ui,sans-serif;height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:10px}
  canvas{background:linear-gradient(#060B1A,#121036);border:2px solid #7C3AED;border-radius:18px}
  .row{display:flex;gap:12px}
  button{padding:14px 22px;border-radius:14px;border:1px solid #00D4FF;background:#0D244D;color:#fff;font-weight:700;font-size:15px}
</style></head>
<body>
<div style="color:#00D4FF;font-weight:700">__TITLE__ • Score: <span id="sc">0</span></div>
<canvas id="c" width="320" height="440"></canvas>
<div class="row"><button ontouchstart="m=-1" ontouchend="m=0" onmousedown="m=-1" onmouseup="m=0">◀ LEFT</button><button onclick="fire()">🔥 FIRE</button><button ontouchstart="m=1" ontouchend="m=0" onmousedown="m=1" onmouseup="m=0">RIGHT ▶</button></div>
<script>
const c=document.getElementById('c'),x=c.getContext('2d');
let px=160,m=0,bullets=[],enemies=[],sc=0,t=0;
function fire(){bullets.push({x:px,y:395});}
function loop(){
  t++;px=Math.max(18,Math.min(302,px+m*5));
  if(t%14===0)fire();
  if(t%36===0)enemies.push({x:24+Math.random()*272,y:-16,v:2.2+Math.random()*1.6});
  bullets.forEach(b=>b.y-=7);bullets=bullets.filter(b=>b.y>-10);
  enemies.forEach(e=>e.y+=e.v);
  enemies=enemies.filter(e=>{
    const hit=bullets.findIndex(b=>Math.abs(b.x-e.x)<16&&Math.abs(b.y-e.y)<16);
    if(hit>=0){bullets.splice(hit,1);sc+=10;document.getElementById('sc').textContent=sc;return false;}
    return e.y<460;
  });
  x.clearRect(0,0,320,440);
  x.fillStyle='#00D4FF';x.beginPath();x.moveTo(px,390);x.lineTo(px-14,420);x.lineTo(px+14,420);x.closePath();x.fill();
  x.fillStyle='#10B981';bullets.forEach(b=>x.fillRect(b.x-2,b.y,4,12));
  x.fillStyle='#F43F5E';enemies.forEach(e=>{x.beginPath();x.arc(e.x,e.y,13,0,Math.PI*2);x.fill();});
  requestAnimationFrame(loop);
}
loop();
</script></body></html>"""

    private const val PUZZLE_2048_HTML = """<!doctype html>
<html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
<title>__TITLE__</title>
<style>
  *{box-sizing:border-box;margin:0;padding:0;user-select:none}
  body{background:#05070E;color:#fff;font-family:system-ui,sans-serif;height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:12px}
  #g{display:grid;grid-template-columns:repeat(4,72px);gap:8px;background:#0E1A35;padding:10px;border-radius:16px;border:1px solid #00D4FF44}
  .t{height:72px;border-radius:12px;display:flex;align-items:center;justify-content:center;font-weight:800;font-size:20px;background:#162547;color:#E2E8F0}
  .row{display:flex;gap:8px}
  button{padding:10px 16px;border-radius:12px;border:1px solid #7C3AED;background:#1D1440;color:#fff;font-weight:700}
</style></head>
<body>
<h3 style="color:#00D4FF">__TITLE__ • Score <span id="s">0</span></h3>
<div id="g"></div>
<div class="row"><button onclick="mv('L')">◀</button><button onclick="mv('U')">▲</button><button onclick="mv('D')">▼</button><button onclick="mv('R')">▶</button><button onclick="init()">↻</button></div>
<script>
let b,sc;
function add(){const e=[];b.forEach((v,i)=>{if(!v)e.push(i);});if(e.length)b[e[Math.floor(Math.random()*e.length)]]=Math.random()<.9?2:4;}
function slide(a){const f=a.filter(Boolean);for(let i=0;i<f.length-1;i++)if(f[i]===f[i+1]){f[i]*=2;sc+=f[i];f[i+1]=0;}const r=f.filter(Boolean);while(r.length<4)r.push(0);return r;}
function mv(d){
  const old=b.join(',');
  for(let i=0;i<4;i++){
    if(d==='L'){const r=slide(b.slice(i*4,i*4+4));for(let j=0;j<4;j++)b[i*4+j]=r[j];}
    if(d==='R'){const r=slide(b.slice(i*4,i*4+4).reverse()).reverse();for(let j=0;j<4;j++)b[i*4+j]=r[j];}
    if(d==='U'){const col=[b[i],b[i+4],b[i+8],b[i+12]],r=slide(col);for(let j=0;j<4;j++)b[i+j*4]=r[j];}
    if(d==='D'){const col=[b[i+12],b[i+8],b[i+4],b[i]],r=slide(col).reverse();for(let j=0;j<4;j++)b[i+j*4]=r[j];}
  }
  if(old!==b.join(',')){add();draw();}
}
function draw(){const el=document.getElementById('g');el.innerHTML='';b.forEach(v=>{const d=document.createElement('div');d.className='t';d.textContent=v||'';if(v)d.style.background=v>=64?'#7C3AED':v>=16?'#0284C7':'#0F766E';el.appendChild(d);});document.getElementById('s').textContent=sc;}
function init(){b=Array(16).fill(0);sc=0;add();add();draw();}
init();
</script></body></html>"""
}
