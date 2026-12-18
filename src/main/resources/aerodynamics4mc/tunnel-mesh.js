// Surface nets over the cell-centred velocity gradient. Q is normalized by (Uin / dx)^2.
const {nx,ny,nz,frames,precision,speed,scale,dt}=config
const step=[ny*nz,nz,1], cells=nx*ny*nz, wall=-32768
const at=(x,y,z)=>x*step[0]+y*nz+z
const clamp=(v,lo,hi)=>Math.max(lo,Math.min(hi,v))
const palette=[[65,45,139],[34,126,190],[18,183,176],[18,41,60],[217,128,56],[255,225,145]]
function rgb(u) {
    const p=clamp(u/16,0,0.99999)*5, k=Math.floor(p)
    return palette[k].map((v,j)=>v+(palette[k+1][j]-v)*(p-k))
}
function field(v) {
    const q=new Float32Array(cells), magnitude=new Float32Array(cells)
    const d=(p,h)=>((v[(p+h)*3]===wall?0:v[3*(p+h)])-(v[3*(p-h)]===wall?0:v[3*(p-h)]))/(2*precision)
    // Register all components in a cell, including cross derivatives.
    for(let i=0;i<cells;i++) {
        const j=i*3
        if(v[j]===wall) continue
        magnitude[i]=Math.sqrt(v[j]**2+v[j+1]**2+v[j+2]**2)*speed/precision
    }
    const diff=(p,h,c)=>((v[3*(p+h)]===wall?0:v[3*(p+h)+c])-(v[3*(p-h)]===wall?0:v[3*(p-h)+c]))/(2*precision)
    for(let x=1;x<nx-1;x++) for(let y=1;y<ny-1;y++) for(let z=1;z<nz-1;z++) {
        const i=at(x,y,z)
        if(v[i*3]===wall) continue
        const xx=d(i,step[0]),yy=diff(i,nz,1),zz=diff(i,1,2)
        q[i]=-.5*(xx*xx+yy*yy+zz*zz)-d(i,nz)*diff(i,step[0],1)
            -d(i,1)*diff(i,step[0],2)-diff(i,1,1)*diff(i,nz,2)
    }
    return {q,magnitude}
}

function surface(q,magnitude,level) {
    const index=new Int32Array(cells).fill(-1), vertices=[], triangles=[]
    const offsets=Array.from({length:8},(_,i)=>at(i&1,i>>1&1,i>>2))
    const edges=[]
    for(let d=0;d<3;d++) for(let i=0;i<8;i++) if(!(i&(1<<d))) edges.push([i,d])
    for(let x=0;x<nx-1;x++) for(let y=0;y<ny-1;y++) for(let z=0;z<nz-1;z++) {
        const p=at(x,y,z)
        let bits=0
        for(let i=0;i<8;i++) if(q[p+offsets[i]]>=level) bits|=1<<i
        if(!bits||bits===255) continue
        let sum=[0,0,0], n=0, u=0
        const normal=[0,0,0]
        for(const [i,d] of edges) {
            const a=p+offsets[i],b=a+step[d],delta=q[b]-q[a]
            normal[d]-=delta
            if((q[a]>=level)===(q[b]>=level)) continue
            const t=(level-q[a])/delta
            sum[0]+=i&1
            sum[1]+=i>>1&1
            sum[2]+=i>>2
            sum[d]+=t
            u+=magnitude[a]+t*(magnitude[b]-magnitude[a])
            n++
        }
        const id=vertices.length/9
        index[p]=id
        const size=Math.hypot(...normal)||1
        vertices.push(x+.5+sum[0]/n,y+.5+sum[1]/n,z+.5+sum[2]/n,
            ...normal.map(a=>a/size),...rgb(u/n))
        // Each crossed edge is shared by exactly four mixed cells.
        for(let d=0;d<3;d++) {
            if((bits&1)===((bits>>(1<<d))&1)) continue
            const a=(d+1)%3,b=(d+2)%3
            if(![x,y,z][a]||![x,y,z][b]) continue
            const m=index[p-step[a]],r=index[p-step[a]-step[b]],s=index[p-step[b]]
            if(m>=0&&r>=0&&s>=0) triangles.push(id,m,r,id,r,s)
        }
    }
    return [vertices,triangles]
}

function bodyMesh(v) {
    const vertices=[],triangles=[]
    for(let x=1;x<nx-1;x++) for(let y=1;y<ny-1;y++) for(let z=1;z<nz-1;z++) {
        const i=at(x,y,z)
        if(v[i*3]!==wall) continue
        for(let d=0;d<3;d++) for(const sign of [-1,1]) {
            if(v[(i+sign*step[d])*3]===wall) continue
            const start=vertices.length/9, normal=[0,0,0]
            normal[d]=sign
            for(let k=0;k<4;k++) {
                const a=[x,y,z]
                a[d]+=sign>0?1:0
                a[(d+1)%3]+=k&1
                a[(d+2)%3]+=k>>1
                vertices.push(...a,...normal,225,237,243)
            }
            triangles.push(start,start+1,start+2,start+2,start+1,start+3)
        }
    }
    return [vertices,triangles]
}

const startView={yaw:.54,pitch:.25,zoom:.755}
const camera={...startView}
function renderer(canvas,v) {
    const gl=canvas.getContext('webgl2',{antialias:true,alpha:true})
    if(!gl) return null
    const program=gl.createProgram()
    function shader(type,source) {
        const s=gl.createShader(type)
        gl.shaderSource(s,source)
        gl.compileShader(s)
        if(!gl.getShaderParameter(s,gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(s))
        gl.attachShader(program,s)
    }
    shader(gl.VERTEX_SHADER,`#version 300 es
        layout(location=0) in vec3 position;
        layout(location=1) in vec3 normal;
        layout(location=2) in vec3 color;
        uniform vec3 camera,centre;
        out vec3 light,base;
        void main(){
            float a=camera.x,b=camera.y;
            mat3 m=mat3(cos(a),0.,sin(a), 0.,1.,0., -sin(a),0.,cos(a));
            mat3 tilt=mat3(1.,0.,0., 0.,cos(b),-sin(b), 0.,sin(b),cos(b));
            vec3 p=tilt*m*(position-centre);
            gl_Position=vec4(p.xy*camera.z/vec2(72.,25.714),p.z/145.,1.);
            light=tilt*m*normal;
            base=color/255.;
        }`)
    shader(gl.FRAGMENT_SHADER,`#version 300 es
        precision highp float;
        in vec3 light,base;
        uniform float opacity;
        out vec4 result;
        void main(){
            vec3 n=normalize(light);
            if(n.z>0.) n=-n;
            float diffuse=max(0.,dot(n,normalize(vec3(-.45,.8,-.6))));
            float rim=pow(1.-abs(n.z),3.);
            result=vec4(base*(.52+.55*diffuse)+.14*rim,opacity);
        }`)
    gl.linkProgram(program)
    if(!gl.getProgramParameter(program,gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(program))
    gl.useProgram(program)
    gl.uniform3f(gl.getUniformLocation(program,'centre'),nx/2,ny/2,nz/2)
    const cam=gl.getUniformLocation(program,'camera'), opacity=gl.getUniformLocation(program,'opacity')
    gl.enable(gl.DEPTH_TEST)
    gl.enable(gl.BLEND)
    gl.blendFuncSeparate(gl.SRC_ALPHA,gl.ONE_MINUS_SRC_ALPHA,gl.ONE,gl.ONE_MINUS_SRC_ALPHA)
    function mesh() {
        const vao=gl.createVertexArray(),a=gl.createBuffer(),b=gl.createBuffer()
        let count=0
        return {
            upload([vertices,indices]) {
                gl.bindVertexArray(vao)
                gl.bindBuffer(gl.ARRAY_BUFFER,a)
                gl.bufferData(gl.ARRAY_BUFFER,new Float32Array(vertices),gl.DYNAMIC_DRAW)
                for(let j=0;j<3;j++) {
                    gl.enableVertexAttribArray(j)
                    gl.vertexAttribPointer(j,3,gl.FLOAT,false,36,12*j)
                }
                gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,b)
                gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,new Uint32Array(indices),gl.DYNAMIC_DRAW)
                count=indices.length
            },
            draw(alpha) {
                gl.bindVertexArray(vao)
                gl.uniform1f(opacity,alpha)
                gl.drawElements(gl.TRIANGLES,count,gl.UNSIGNED_INT,0)
            }
        }
    }
    const body=mesh(),flow=mesh()
    let cached,offset=-1
    body.upload(bodyMesh(v))
    return {
        update(v,level) {
            if(offset!==v.byteOffset) {
                cached=field(v)
                offset=v.byteOffset
            }
            const {q,magnitude}=cached
            flow.upload(surface(q,magnitude,level))
        },
        draw(){
            gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT)
            gl.uniform3f(cam,camera.yaw,camera.pitch,camera.zoom)
            body.draw(1)
            flow.draw(.78)
        }
    }
}
