const $=id=>document.getElementById(id)
const panels=[],probe=[38,32,32], stride=3*cells
let current=frames-1,playing=false,zh=navigator.language.startsWith('zh'),timer
const text=(en,cn)=>zh?cn:en
const vertical=()=>$('axis').value==='side'
const plane=(x,y)=>vertical()?at(x,y,probe[2]):at(x,probe[1],nz-1-y)
const point=()=>at(...probe)
const raw=(p,i=current)=>p.values.subarray(i*stride,(i+1)*stride)
const fmt=v=>v===null?text('Solid','实体'):v.toFixed(2)+' m/s'
const axisName=()=>vertical()?'Z':'Y'
const coord=(i,n)=>((i+.5-n/2)/scale).toFixed(2)
const level=()=>10**Number($('q').value)
function sample(p,i) {
    const v=raw(p,i), j=point()*3
    if(v[j]===wall) return null
    const a=[v[j],v[j+1],v[j+2]].map(u=>u*speed/precision)
    return [Math.hypot(...a),...a]
}

function localize() {
    document.documentElement.lang=zh?'zh-CN':'en'
    for(const el of document.querySelectorAll('[data-zh]')) {
        if(!el.dataset.en) el.dataset.en=el.textContent
        el.textContent=text(el.dataset.en,el.dataset.zh)
    }
    $('lang').textContent=text('中文','EN')
    const dir={east:'东',west:'西',south:'南',north:'北'}[config.direction]
    $('spec').textContent=text('Flow to '+config.direction,'吹向'+dir)+'   ·   '+speed+' m/s   ·   '+[nx,ny,nz].join(' × ')+'   ·   Δx '+(1/scale).toFixed(2)+' m'
    panels.forEach((p,i)=>p.el.querySelector('.name').textContent=i?text('Revision','改造后'):text('Baseline','基准'))
    playText()
}

function historyChart() {
    const c=$('chart'),ctx=c.getContext('2d'),w=c.width,h=c.height
    ctx.clearRect(0,0,w,h)
    const histories=panels.map(p=>Array.from({length:frames},(_,i)=>sample(p,i)))
    const max=Math.max(1.4*speed,...histories.flat().map(row=>row?row[0]*1.1:0))
    const y=v=>h-6-(h-12)*v/max, x=i=>8+(w-16)*i/(frames-1)
    ctx.strokeStyle='#39515e'
    ctx.lineWidth=2
    ctx.beginPath()
    ctx.moveTo(0,y(speed));ctx.lineTo(w,y(speed))
    ctx.moveTo(x(current),0);ctx.lineTo(x(current),h)
    ctx.stroke()
    for(let j=0;j<histories.length;j++){
        const rows=histories[j]
        ctx.strokeStyle=ctx.fillStyle=panels[j].accent
        ctx.lineWidth=4
        ctx.beginPath()
        rows.forEach((r,i)=>{if(r)ctx.lineTo(x(i),y(r[0]))})
        ctx.stroke()
        if(rows[current]) {
            ctx.beginPath()
            ctx.arc(x(current),y(rows[current][0]),6,0,Math.PI*2)
            ctx.fill()
        }
    }
    const a=histories[0][current],b=histories[1]?.[current]
    $('difference').textContent=a&&b?'B − A   '+(b[0]>=a[0]?'+':'')+fmt(b[0]-a[0]):''
    $('coord').textContent='X '+coord(probe[0],nx)+'   Y '+coord(probe[1],ny)+'   Z '+coord(probe[2],nz)
}

function cut(p) {
    const ctx=p.cut.getContext('2d'), v=raw(p),ny2=vertical()?ny:nz
    const temp=p.temp, img=temp.createImageData(nx,ny2), colors=img.data
    const ux=new Float32Array(nx*ny2),uy=new Float32Array(nx*ny2)
    for(let j=0;j<ny2;j++) for(let i=0;i<nx;i++){
        const k=3*plane(i,ny2-1-j),a=j*nx+i
        const color=v[k]===wall?[226,238,242]:rgb(Math.hypot(v[k],v[k+1],v[k+2])*speed/precision)
        if(v[k]!==wall){
            ux[a]=v[k]
            uy[a]=vertical()?-v[k+1]:v[k+2]
        }
        colors.set([...color,255],4*a)
    }
    temp.putImageData(img,0,0)
    ctx.save()
    ctx.scale(p.cut.width/nx,p.cut.height/ny2)
    ctx.drawImage(temp.canvas,0,0)
    ctx.lineWidth=.12
    ctx.strokeStyle='#94b1bf66'
    ctx.beginPath()
    for(let i=nx*7/8;i<nx+ny2;i+=2) {
        const left=Math.max(i-ny2,nx*7/8)
        ctx.moveTo(left,i-left);ctx.lineTo(i,0)
    }
    ctx.stroke()
    if($('lines').checked) {
        const vector=(x,y)=>{
            if(x<.5||y<.5||x>=nx-1||y>=ny2-1) return null
            const i=Math.floor(x-.5),j=Math.floor(y-.5),p=j*nx+i
            if(v[3*plane(Math.floor(x),ny2-1-Math.floor(y))]===wall) return null
            const a=x-i-.5,b=y-j-.5
            const mix=f=>(1-b)*((1-a)*f[p]+a*f[p+1])+b*((1-a)*f[p+nx]+a*f[p+nx+1])
            const u=mix(ux),w=mix(uy),l=Math.hypot(u,w)
            return l<2?null:[u/l,w/l]
        }
        ctx.lineWidth=.125
        ctx.strokeStyle='rgba(235,250,255,.52)'
        ctx.beginPath()
        for(let j=2;j<ny2;j+=4){
            let x=.6,y=j
            ctx.moveTo(x,y)
            for(let k=0;k<230;k++){
                const a=vector(x,y)
                if(!a)break
                const b=vector(x+.35*a[0],y+.35*a[1])
                if(!b)break
                x+=.7*b[0];y+=.7*b[1]
                ctx.lineTo(x,y)
                if(k%43===21) {
                    for(const s of [-.35,.35]){
                        ctx.lineTo(x-b[0]-s*b[1],y-b[1]+s*b[0]);ctx.moveTo(x,y)
                    }
                }
            }
        }
        ctx.stroke()
    }
    const x=probe[0]+.5,y=vertical()?ny-probe[1]-.5:probe[2]+.5
    for(const [color,width] of [['#040d14',.54],[p.accent,.25]]) {
        ctx.strokeStyle=color;ctx.lineWidth=width;ctx.beginPath()
        ctx.arc(x,y,1.05,0,Math.PI*2)
        ctx.moveTo(x-2,y);ctx.lineTo(x+2,y)
        ctx.moveTo(x,y-2);ctx.lineTo(x,y+2);ctx.stroke()
    }
    ctx.restore()
    const row=sample(p,current)
    p.el.querySelector('output').textContent=fmt(row?row[0]:null)
    p.el.querySelector('.vx').textContent=row?(row[1]>0?'+':'')+row[1].toFixed(2)+' m/s':'—'
}
function redraw() {
    $('frame').textContent=(current+1)+' / '+frames
    $('time').textContent=((current+1)*dt).toFixed(2)+' s'
    $('timeline').value=current
    $('depth').textContent=axisName()+' '+coord(+$('layer').value,vertical()?nz:ny)+' m'
    panels.forEach(cut)
    historyChart()
}
function refresh3d() {
    $('level').textContent=(level()*(speed*scale)**2).toPrecision(3)+' s⁻²'
    panels.forEach(p=>{
        p.solid.hidden=!$('show3d').checked
        if(!p.solid.hidden&&p.renderer){
            p.renderer.update(raw(p),level())
            p.renderer.draw()
        }
    })
}
function seek(i) {
    current=clamp(i,0,frames-1)
    redraw()
    refresh3d()
}
function playText(){
    $('play').textContent=playing?text('Ⅱ Pause','Ⅱ 暂停'):text('▶ Play','▶ 播放')
}
function play() {
    clearTimeout(timer)
    if(!playing)return
    const start=performance.now()
    seek((current+1)%frames)
    timer=setTimeout(play,Math.max(0,120-(performance.now()-start)))
}

function pointer(canvas,action) {
    let last
    const pos=e=>{
        const r=canvas.getBoundingClientRect()
        return [clamp((e.clientX-r.left)/r.width,0,.9999),clamp((e.clientY-r.top)/r.height,0,.9999)]
    }
    canvas.onpointerdown=e=>{
        canvas.setPointerCapture(e.pointerId)
        last=pos(e)
        action(...last,0,0)
    }
    canvas.onpointermove=e=>{
        if(!canvas.hasPointerCapture(e.pointerId)||!last)return
        const p=pos(e)
        action(...p,p[0]-last[0],p[1]-last[1])
        last=p
    }
}
function orbit(){
    panels.forEach(p=>p.renderer?.draw())
}
function addPanel(values,index) {
    const el=$('panel').content.firstElementChild.cloneNode(true)
    $('panels').appendChild(el)
    el.querySelector('b').textContent=index?'B':'A'
    const aux=document.createElement('canvas')
    aux.width=nx;aux.height=ny
    const p={values,el,cut:el.querySelector('.cut'),solid:el.querySelector('.solid'),
        accent:getComputedStyle(el).getPropertyValue('--accent').trim(),temp:aux.getContext('2d')}
    panels.push(p)
    try {p.renderer=renderer(p.solid,raw(p))} catch(err) {console.warn(err)}
    if(!p.renderer){
        $('show3d').checked=false
        $('show3d').disabled=true
        $('q').disabled=true
        $('reset').textContent='WebGL 2 unavailable'
        $('reset').disabled=true
    }
    pointer(p.cut,(u,v)=>{
        probe[0]=Math.floor(u*nx)
        if(vertical())probe[1]=ny-1-Math.floor(v*ny)
        else probe[2]=Math.floor(v*nz)
        redraw()
    })
    pointer(p.solid,(u,v,du,dv)=>{
        camera.yaw+=du*4
        camera.pitch=clamp(camera.pitch+dv*3,-1.54,1.54)
        orbit()
    })
    p.solid.onwheel=e=>{
        e.preventDefault()
        camera.zoom=clamp(camera.zoom*Math.exp(-e.deltaY*.001),.55,4)
        orbit()
    }
}

function save() {
    const out=['case,time_s,x_block,y_block,z_block,speed_mps,vx_mps,vy_mps,vz_mps']
    for(let i=0;i<frames;i++) panels.forEach((p,j)=>{
        const row=sample(p,i)
        out.push([j?'B':'A',((i+1)*dt).toFixed(5),...probe.map((v,k)=>coord(v,[nx,ny,nz][k])),
            ...(row?row.map(v=>v.toFixed(5)):['','','',''])].join(','))
    })
    const link=document.createElement('a')
    link.href=URL.createObjectURL(new Blob([out.join('\n')],{type:'text/csv'}))
    link.download='wind-probe.csv'
    link.click()
    setTimeout(()=>URL.revokeObjectURL(link.href),1000)
}
async function start(){
    if(typeof DecompressionStream!=='function')throw Error('Use a recent browser / 请用新版浏览器打开')
    for(let i=0;i<data.length;i++){
        const encoded=atob(data[i])
        data[i]=null
        const compressed=new Uint8Array(encoded.length)
        for(let k=0;k<encoded.length;k++)compressed[k]=encoded.charCodeAt(k)
        const stream=new Blob([compressed]).stream().pipeThrough(new DecompressionStream('gzip'))
        const values=new Int16Array(await new Response(stream).arrayBuffer())
        if(values.length!==frames*stride)throw Error('Incomplete wind field')
        addPanel(values,i)
    }
    $('view').hidden=false
    $('timeline').max=frames-1
    $('timeline').oninput=e=>seek(+e.target.value)
    $('play').onclick=()=>{playing=!playing;playText();play()}
    $('layer').max=ny-1
    $('layer').value=probe[1]
    $('layer').oninput=e=>{probe[vertical()?2:1]=+e.target.value;redraw()}
    $('axis').onchange=()=>{$('layer').value=probe[vertical()?2:1];redraw()}
    $('lines').onchange=redraw
    $('q').oninput=refresh3d
    $('show3d').onchange=refresh3d
    $('reset').onclick=()=>{Object.assign(camera,startView);orbit()}
    $('lang').onclick=()=>{zh=!zh;localize();redraw()}
    $('csv').onclick=save
    pointer($('chart'),u=>seek(Math.round(u*(frames-1))))
    localize()
    seek(current)
    $('notice').hidden=true
}
start().catch(e=>{$('notice').textContent=e.message;console.error(e)})
