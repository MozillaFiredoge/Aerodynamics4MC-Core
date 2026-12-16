/* The canvas is a diagnostic of solver fields. No event track, seeded wind or rain sprites. */
(() => {
    "use strict";
    const {nx,nz,sx,dx,dz,exner} = WeatherSlice;
    const {simulate,frames,surfaces} = WeatherExperiment;
    const $ = id => document.getElementById(id);
    const clamp = (v,max=1) => Math.max(0,Math.min(max,v));
    const pad = n => String(n).padStart(2,"0");
    const clock = t => [Math.floor(t/3600), Math.floor(t/60)%60,Math.floor(t)%60].map(pad).join(":");
    const fixed = (n,k=2) => (Math.abs(n) < 0.5*10**(-k) ? 0 : n).toFixed(k);
    const wind = n => (Math.abs(n) < .005 ? "" : n > 0 ? "→ " : "← ") + fixed(Math.abs(n));
    const signed = n => (n >= .005 ? "+" : "") + fixed(n);
    const palette = {green:"#74e5c8",blue:"#83bcff",muted:"#9db7c5"};
    let surface = "coast", water = [...surfaces.coast], history = [], index = 0, peak = 0;
    let ready = false, playback = 0, pending = 0, cursor = -1, altitude = 0;
    // Keep the comparison time when changing inputs. Initial view is 70 minutes.
    const initialView=70*60/WeatherExperiment.interval;
    let comparison=initialView;

    function canvas(id) {
        const c = $(id), w = c.clientWidth, h = c.clientHeight, d = Math.min(2,devicePixelRatio || 1);
        if (c.width !== Math.round(w*d) || c.height !== Math.round(h*d)) {
            c.width = Math.round(w*d);
            c.height = Math.round(h*d);
        }
        const ctx = c.getContext("2d");
        ctx.setTransform(d,0,0,d,0,0);
        ctx.clearRect(0,0,w,h);
        return {ctx,w,h};
    }

    function copy({s,stats}) {
        const frame = {...stats, evaporated:s.evaporated, initial:s.initial};
        for (const key of ["theta","cloud","rain","u","w","surface","rate"]) {
            frame[key+"Field"] = Float32Array.from(s[key]);
        }
        return frame;
    }

    function get(field,x,z,width=nx,height=nz) {
        x = clamp(x,width-1);
        z = clamp(z,height-1);
        const i = Math.min(width-2,Math.floor(x)), j = Math.min(height-2,Math.floor(z));
        const a = j*sx+i, tx = x-i, tz = z-j;
        return (field[a]*(1-tx)+field[a+1]*tx)*(1-tz)+(field[a+sx]*(1-tx)+field[a+sx+1]*tx)*tz;
    }

    // Each pixel is interpolated from the prognostic fields. Contrast temperature
    // against the horizontal mean at each height, to keep the lapse rate out of it.
    const layer = document.createElement("canvas");
    layer.width = nx*7;
    layer.height = nz*7;
    const paint = layer.getContext("2d");
    const pixels = paint.createImageData(layer.width, layer.height);
    const anomaly = new Float32Array(sx*nz);
    function plotAir(ctx,w,h,f) {
        for (let j=0; j<nz; ++j) {
            let avg = 0;
            for (let i=0; i<nx; i++) avg += f.thetaField[i+j*sx]/nx;
            for (let i=0; i<nx; i++) anomaly[i+j*sx] = (f.thetaField[i+j*sx]-avg)*exner[j];
        }
        const data = pixels.data;
        let p=0;
        for (let y=0; y<layer.height; y++) {
            const z = nz-(y+.5)/7-.5, lower = y/layer.height;
            for (let px=0; px<layer.width; px++) {
                const x = (px+.5)/7-.5;
                const t = get(anomaly,x,z), heat = 1-Math.exp(-Math.max(0,t)*.94);
                const cool = 1-Math.exp(Math.min(0,t)*1.5);
                const cloud = 1-Math.exp(-get(f.cloudField,x,z)*3550);
                const rain = 1-Math.exp(-get(f.rainField,x,z)*3100);
                let r = 11+16*lower+164*heat+5*cool;
                let g = 27+27*lower+49*heat+40*cool;
                let b = 42+32*lower-3*heat+65*cool+47*rain;
                const light = 1-.25*rain;
                data[p++] = r*(1-cloud)+207*cloud*light;
                data[p++] = g*(1-cloud)+226*cloud*light;
                data[p++] = b*(1-cloud)+241*cloud*light;
                data[p++] = 255;
            }
        }
        paint.putImageData(pixels,0,0);
        ctx.drawImage(layer,0,0,w,h);

        ctx.save();
        for (let j=0; j<nz; ++j) for (let i=0; i<nx; ++i) {
            const a = j*sx+i, density = f.rainField[a]*1000;
            if (density < .002) continue;
            const tilt = clamp(0.5+f.uField[a]/8)*2-1;
            ctx.strokeStyle = "rgba(134,205,255,"+clamp(.15+density*3,.94)+")";
            ctx.lineWidth = w<500 ? .85 : 1.35;
            for (let n=0; n<3; ++n) {
                const x=(i+(n+.5)/3)*w/nx, y=h-(j+.25+((i*7+j*3+n*4)%10)*.05)*h/nz;
                const size = (0.2+clamp(density*2))*h/nz;
                ctx.beginPath();
                ctx.moveTo(x,y-size/2);
                ctx.lineTo(x+tilt*size,y+size/2);
                ctx.stroke();
            }
        }
        ctx.restore();
    }

    function plotWind(ctx,w,h,f) {
        const cols = Math.max(8,Math.floor(w/43)), rows = Math.max(6,Math.floor(h/37));
        ctx.save();
        ctx.lineCap = ctx.lineJoin = "round";
        for (let j=0; j<rows; ++j) for (let i=0; i<cols; ++i) {
            const x = (i+.5)/cols, z=(j+.5)/rows;
            const u = get(f.uField,x*nx,z*nz-.5,nx+1,nz);
            const v = get(f.wField,x*nx-.5,z*nz,nx,nz+1);
            const speed = Math.hypot(u,v);
            if (speed < .018) continue;
            const angle = Math.atan2(-v*h/(nz*dz),u*w/(nx*dx));
            const size = Math.min(1,w/550+.28) * (6+23*(1-Math.exp(-speed)));
            ctx.save();
            ctx.translate(x*w,(1-z)*h);
            ctx.rotate(angle);
            ctx.globalAlpha = Math.min(1,.32+.72*Math.sqrt(speed));
            ctx.beginPath();
            ctx.moveTo(-size/2,0); ctx.lineTo(size/2,0);
            ctx.lineTo(size/2-4,-3); ctx.moveTo(size/2,0); ctx.lineTo(size/2-4,3);
            ctx.strokeStyle = "#0a223369";
            ctx.lineWidth = 3.1;
            ctx.stroke();
            ctx.strokeStyle = "#a6ffdf";
            ctx.lineWidth = 1.55;
            ctx.stroke();
            ctx.restore();
        }
        ctx.restore();
    }

    function paintGround(f) {
        const {ctx,w,h}=canvas("ground");
        for (let i=0; i<nx; ++i) {
            const x=i*w/nx, wet=water[i];
            ctx.fillStyle = "rgb("+(83-64*wet)+","+(54+16*wet)+","+(34+65*wet)+")";
            ctx.fillRect(x,0,w/nx+1,h);
            ctx.fillStyle = wet >= .5 ? "#6dcbe9" : "#ffb165";
            ctx.fillRect(x,0,w/nx+.5,3);
            if (i && wet !== water[i-1]) {
                ctx.fillStyle="#ffffff50";
                ctx.fillRect(x,0,.8,h);
            }
        }
        ctx.fillStyle="#e0edef";
        ctx.font="12px system-ui";
        ctx.textAlign="center";
        const bay = surface === "bay" || surface === "generator";
        for (const fraction of [.25,.75]) {
            const i=nx*fraction;
            const name = bay ? (fraction < .5 ? "南" : "北") :
                water[i] !== water[i-1] ? "水陆交界" : water[i]>.5 ? "水面" : "陆面";
            const degrees = (f.surfaceField[i]+f.surfaceField[i-1])/2-273.15;
            ctx.fillText(name+"   "+degrees.toFixed(1)+" °C",w*fraction,h*.64);
        }
    }

    function paintField(f) {
        const {ctx,w,h}=canvas("field");
        plotAir(ctx,w,h,f);
        ctx.strokeStyle = "#def5ff21";
        ctx.setLineDash([3,6]);
        ctx.lineWidth = 1;
        for (let i=1; i<4; ++i) {
            ctx.beginPath();
            ctx.moveTo(0,h*i/4); ctx.lineTo(w,h*i/4);
            ctx.moveTo(w*i/4,0); ctx.lineTo(w*i/4,h);
            ctx.stroke();
        }
        ctx.strokeStyle="#d9fff975";
        ctx.beginPath();
        ctx.moveTo(w/2,0); ctx.lineTo(w/2,h); ctx.stroke();
        ctx.setLineDash([]);
        plotWind(ctx,w,h,f);
        ctx.font="11px monospace";
        for (let i=0; i<4; ++i) {
            const y = i*h/4+3;
            ctx.fillStyle="#0b1828aa"; ctx.fillRect(0,y,56,18);
            ctx.fillStyle="#aec6d4"; ctx.fillText((1440-360*i)+" m",7,y+13);
        }
        if (cursor>=0 && ready) {
            const i = Math.min(nx-1,Math.floor(cursor*nx));
            const x = (i+.5)*w/nx;
            ctx.fillStyle="#ffffff99";
            ctx.fillRect(x,0,1,h);
            const j = Math.round(nz*altitude), a = i+j*sx;
            const v = f.wField[a], arrow = Math.abs(v)<.005 ? "" : v>0 ? "↑ " : "↓ ";
            const left = x<w/2 ? x+9 : x-163;
            ctx.fillRect(0,h*(1-j/nz),w,1);
            ctx.fillStyle="#071720ed";
            ctx.fillRect(left,10,154,96);
            ctx.fillStyle="#def7fa";
            ctx.font="12px system-ui";
            ctx.fillText("地表   "+fixed(f.surfaceField[i]-273.15,1)+" °C",left+10,30);
            ctx.fillText("近地风   "+wind((f.uField[i]+f.uField[i+1])/2)+" m/s",left+10,51);
            ctx.fillText(j*dz+" m   "+arrow+fixed(Math.abs(v))+" m/s",left+10,72);
            ctx.fillText("雨强   "+fixed(f.rateField[i])+" mm/h",left+10,93);
        }
        paintGround(f);
    }

    function paintTrend() {
        const {ctx,w,h}=canvas("trend");
        for (let j=1; j<=3; ++j) {
            ctx.fillStyle="#29404c";ctx.fillRect(w*j/4,10,1,h-15);
        }
        for (const [key,color] of [["low",palette.green],["rate",palette.blue]]) {
            const max = Math.max(.01,...history.map(f=>Math.abs(f[key])));
            const level = f=>h-4-(h-15)*Math.abs(f[key])/max;
            ctx.strokeStyle=color;
            ctx.lineWidth=1.75;
            ctx.beginPath();
            history.forEach((f,n)=>ctx.lineTo(w*n/frames,level(f)));
            ctx.stroke();
            const x = w*index/frames;
            ctx.beginPath();ctx.arc(x,level(history[index]),3.3,0,2*Math.PI);
            ctx.fillStyle=color;ctx.fill();
        }
        ctx.fillStyle="#eaf5ff80";
        ctx.fillRect(w*index/frames,6,1,h-6);
    }

    function show(n) {
        index=n;
        const f=history[n];
        if (!f) return;
        paintField(f);
        paintTrend();
        $("low").textContent=wind(f.low);
        $("high").textContent=wind(f.high);
        $("dT").textContent=signed(f.deltaT);
        $("rate").textContent=fixed(f.rate);
        $("time").textContent=clock(f.time);
        $("scrub").value=n;
        if (ready) {
            comparison=n;
            const at=f.rateField.indexOf(Math.max(...f.rateField));
            const peakTitle=at<3 || at>=nx-3 ? "近边界雨峰" : "采样雨峰";
            $("status").textContent=peak && n===peak ? peakTitle : n===frames ? "模拟结束" : playback ? "回放中" : "已暂停";
        }
        $("check").textContent="低层压差 "+signed(f.deltaP)+" Pa　·　输运 CFL 上界峰值 "+fixed(f.peakCfl,3)+" / 0.78";
        const amounts = {"初始水汽":f.initial,"累计蒸发":f.evaporated,"当前水汽":f.vapour,"云水":f.cloud,
            "空中雨水":f.rain,"累计落地":f.fallen,"收支误差":Math.abs(f.balance)};
        $("ledger").innerHTML=Object.entries(amounts).map(([label,v])=>
            "<div>"+label+"<b>"+(label==="收支误差" ? v.toExponential(1) : fixed(v,4))+"</b></div>").join("");
    }

    function stop(fromStart=false) {
        clearInterval(playback);
        playback=0;
        $("play").textContent = fromStart || index===frames ? "从头看" : "播放";
    }

    function seek(n) {
        if (!ready) return;
        index=n;
        stop();
        show(n);
    }

    $("play").onclick=()=>{
        if (playback) {stop(); show(index); return;}
        if ($("play").textContent==="从头看") show(0);
        $("play").textContent="暂停";
        playback=setInterval(()=>{
            if (index<frames) show(index+1);
            if (index===frames) stop();
        },85);
    };
    $("peak").onclick=()=>{seek(peak);stop(true);};
    $("scrub").oninput=event=>seek(Number(event.target.value));
    const fraction = e => clamp((e.clientX-e.target.getBoundingClientRect().left)/e.target.clientWidth);
    $("trend").onpointerdown=e=>{e.target.setPointerCapture(e.pointerId); seek(Math.round(frames*fraction(e)));};
    $("trend").onpointermove=e=>{if (e.target.hasPointerCapture(e.pointerId)) seek(Math.round(frames*fraction(e)));};
    $("field").onpointermove=e=>{
        if (!ready) return;
        cursor=fraction(e);
        altitude=clamp(1-e.offsetY/e.target.clientHeight);
        paintField(history[index]);
    };
    $("field").onpointerleave=()=>{cursor=-1;if(ready) paintField(history[index]);};
    window.addEventListener("resize",()=>show(index));

    function describe() {
        const last=history[frames], maxWind=Math.max(...history.map(f=>f.maxU));
        const onset=history.find(f=>f.rate>=.01);
        const title=maxWind<.01 ? "没有可测的水平风" : peak ? "有环流，也有雨" : "有风，未测到地面雨";
        let note;
        if (!onset && maxWind<.01) {
            note="两小时内没有形成明显的环流。试试拖动地表，或恢复日照。";
        } else if (!onset) {
            note="地面最大雨强始终低于 0.01 mm/h。试试增加初始水汽，观察气流能否带来降雨。";
        } else {
            note="在 "+clock(onset.time)+" 首次测到地面雨强达到 0.01 mm/h。全程平均累计落地 "+fixed(last.fallen,4)+" mm。";
        }
        if (onset && !$("evap").checked) note+=" 蒸发已关闭，这些水来自初始大气。";
        if (peak) {
            const f=history[peak].rateField, at=f.indexOf(Math.max(...f));
            if (at<3 || at>=nx-3) note+=" 雨峰靠近封闭边界，强度受墙面影响。";
        }
        if (surface==="island" && maxWind>=.01) note+=" 岛心的水平风对消，可看两侧箭头。";
        $("summary").innerHTML="<b>两小时内 · "+title+"</b>"+note;
    }

    function settings() {
        $("sunOut").textContent=$("sun").value+" W/m²";
        $("humidOut").textContent=$("humid").value+"%";
        $("coverage").textContent="水面 "+fixed(water.reduce((a,b)=>a+b)/nx*100,1)+"%";
        document.querySelectorAll("[data-land]").forEach(b=>b.setAttribute("aria-pressed",String(b.dataset.land===surface)));
        const hint = {
            bay:"取自迎风湾存档。南在左，北在右。32 条采样带的水面占比已拉伸至 7.68 km。",
            generator:"同一片迎风湾，地形生成器将 1,024 个采样位置全部归为水面。仅替换地表输入。",
            island:"岛两侧都是海。试着拖动下方地表条，改变岛屿的宽度。",
            custom:"按下并拖动可继续画水或陆地。松手后重新计算整段天气。"
        };
        $("surfaceInfo").textContent=hint[surface] || "在剖面底部的地表条上按下并拖动，可以画出自己的海岸。松手后重新计算。";
    }

    function restart(delay=0) {
        clearTimeout(pending);
        ready=false;
        cursor=-1;
        stop();
        settings();
        $("status").textContent="计算中";
        $("summary").textContent="正在根据地表和水汽计算两小时的变化…";
        $("progress").style.transform="scaleX(0)";
        $("play").disabled=$("peak").disabled=$("scrub").disabled=true;
        history=[];
        index=peak=0;
        const run = simulate(water,{sunlight:Number($("sun").value),humidity:Number($("humid").value)/100,
            evaporation:$("evap").checked});
        history.push(copy(run.next().value));
        show(0);
        function batch() {
            const until=performance.now()+32;
            try {
                do {
                    const {value}=run.next();
                    history.push(copy(value));
                    if (value.stats.rate > history[peak].rate) peak=value.n;
                } while (history.length<=frames && performance.now()<until);
                const n=history.length-1;
                $("progress").style.transform="scaleX("+(n/frames)+")";
                if (n<frames) {
                    $("status").textContent="计算中 "+Math.round(n*100/frames)+"%";
                    show(n);
                    pending=setTimeout(batch,0);
                } else {
                    if (history[peak].rate<.01) peak=0;
                    ready=true;
                    $("play").disabled=$("scrub").disabled=false;
                    $("peak").disabled=!peak;
                    show(comparison);
                    stop(true);
                    describe();
                    document.body.dataset.ready="yes";
                }
            } catch(error) {
                $("status").textContent="计算中止";
                $("summary").textContent=error.message;
                console.error(error);
            }
        }
        document.body.dataset.ready="no";
        pending=setTimeout(batch,delay);
    }

    function switchLand(key) {
        surface=key;
        water=[...surfaces[surface]];
        restart();
    }
    document.querySelectorAll("[data-land]").forEach(b=>b.onclick=()=>switchLand(b.dataset.land));
    $("reset").onclick=()=>{
        comparison=initialView;
        $("sun").value=620; $("humid").value=95; $("evap").checked=true;
        switchLand("coast");
    };
    for (const id of ["sun","humid"]) $(id).oninput=()=>restart(160);
    $("evap").onchange=()=>restart();
    for (const [id,input,value] of [["dark","sun",0],["sunny","sun",620],["dry","humid",45],["wet","humid",95]])
        $(id).onclick=()=>{$(input).value=value;restart();};

    let brush=0, prev=-1;
    const cell = e => Math.min(nx-1,Math.floor(nx*fraction(e)));
    function draw(e) {
        if (prev<0) return;
        const col=cell(e);
        for (let i=Math.min(prev,col); i<=Math.max(prev,col); ++i) water[i]=brush;
        prev=col;
        settings();
        paintGround(history[index]);
    }
    $("ground").onpointerdown=e=>{
        e.target.setPointerCapture(e.pointerId);
        stop();
        clearTimeout(pending);
        ready=false;
        document.body.dataset.ready="no";
        surface="custom";
        prev=cell(e);
        brush=water[prev]>.5 ? 0 : 1;
        $("status").textContent="编辑中";
        draw(e);
    };
    $("ground").onpointermove=draw;
    $("ground").onlostpointercapture=()=>{if(prev>=0){prev=-1;restart();}};
    restart();
})();
