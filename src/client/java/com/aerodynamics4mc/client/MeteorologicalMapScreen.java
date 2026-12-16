package com.aerodynamics4mc.client;

import com.aerodynamics4mc.network.packet.AeroLocalWeatherPacket;
import com.aerodynamics4mc.network.packet.AeroMesoscaleMapPacket;
import com.aerodynamics4mc.runtime.WorldWrap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

//? >=1.21.11 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}

import java.util.Locale;

/** A north-up field chart. Wind is the selected layer, rain and cloud are observed columns. */
public final class MeteorologicalMapScreen extends Screen {
    private static final int PAPER=0xFF10212A, INK=0xFFE7F2EC, SUB=0xFFA9C4C4, GOLD=0xFFFFD880;
    private static final int[] SCALES = {7,11,17,33};
    private static final String[] DIRECTIONS = {"north","north_east","east","south_east","south","south_west","west","north_west"};
    private enum Field { WIND, RAIN, HUMIDITY, SURFACE, LIFT }
    private static final Field[] FIELDS = Field.values();
    private final ClientMeteorologicalMapData data;
    private Field field = Field.WIND;
    private int refreshTicks=20, scale=0, originX, originZ;
    private int gridLeft, gridTop, pitch, count, side, chartWidth;
    private int pinX, pinZ;
    private boolean pinned;
    private AeroLocalWeatherPacket weather;
    private int rainOffsetX, rainOffsetZ;

    public MeteorologicalMapScreen(ClientMeteorologicalMapData data) {
        super(label("title"));
        this.data=data;
    }

    private static Component label(String name, Object... args) {
        return Component.translatable("screen.aerodynamics4mc.meteorological_map."+name,args);
    }

    @Override
    public void tick() {
        var packet = data.latest();
        if (--refreshTicks<=0) {
            data.requestRefresh(packet==null?0:packet.getLayer());
            refreshTicks=20;
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private boolean key(int code) {
        if (code>=GLFW.GLFW_KEY_1 && code<GLFW.GLFW_KEY_1+FIELDS.length) {
            field=FIELDS[code-GLFW.GLFW_KEY_1];
        } else if (code==GLFW.GLFW_KEY_EQUAL || code==GLFW.GLFW_KEY_KP_ADD) {
            scale=Math.max(0,scale-1);
        } else if (code==GLFW.GLFW_KEY_MINUS || code==GLFW.GLFW_KEY_KP_SUBTRACT) {
            scale=Math.min(SCALES.length-1,scale+1);
        } else if (code==GLFW.GLFW_KEY_PAGE_UP || code==GLFW.GLFW_KEY_PAGE_DOWN) {
            var p=data.latest();
            if (p!=null) {
                data.requestRefresh(Math.clamp(p.getLayer()+(code==GLFW.GLFW_KEY_PAGE_UP?1:-1),0,p.getActiveLayers()-1));
                refreshTicks=20;
            }
        } else return false;
        return true;
    }

    private boolean inside(int x,int y) {
        return x>=gridLeft && x<gridLeft+side && y>=gridTop && y<gridTop+side;
    }

    private boolean click(int x,int y) {
        if (pitch<=0) return false;
        if (inside(x,y)) {
            int cx=originX+(x-gridLeft)/pitch, cz=originZ+(y-gridTop)/pitch;
            pinned=!pinned || pinX!=cx || pinZ!=cz;
            pinX=cx;
            pinZ=cz;
        } else if (y>=gridTop-19 && y<gridTop-3 && x>=gridLeft && x<gridLeft+chartWidth) {
            field=FIELDS[(x-gridLeft)*FIELDS.length/chartWidth];
        } else if (y>=gridTop+side+1 && y<=gridTop+side+17 && x>=gridLeft && x<gridLeft+side) {
            scale=(scale+1)%SCALES.length;
        } else return false;
        return true;
    }

    //? >=1.21.11 {
    @Override
    public boolean keyPressed(KeyEvent event) {
        return key(event.key()) || super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event,boolean twice) {
        return (event.button()==0 && click((int)event.x(),(int)event.y())) || super.mouseClicked(event,twice);
    }
    //?} <1.21.11 {
    /*@Override
    public boolean keyPressed(int code,int scan,int mods) {
        return key(code) || super.keyPressed(code,scan,mods);
    }

    @Override
    public boolean mouseClicked(double x,double y,int button) {
        return (button==0 && click((int)x,(int)y)) || super.mouseClicked(x,y,button);
    }
    *///?}

    @Override
    public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick) {
        g.fill(0,0,width,height,0xBA081219);
        var p=data.latest();
        if (p==null || minecraft==null || minecraft.level==null || !p.getDimensionType().equals(minecraft.level.dimension().identifier())) {
            g.drawCenteredString(font,label("no_data"),width/2,height/2,INK);
            return;
        }
        count=Math.min(p.getGridWidth(),SCALES[scale]);
        int panel=Math.clamp(width/3,106,152);
        pitch=Math.max(1,Math.min(420,Math.min(height-64,width-panel-29))/count);
        side=pitch*count;
        chartWidth=side+panel+9;
        gridLeft=(width-chartWidth)/2;
        gridTop=(height-side)/2+10;
        int px=p.getPlayerCellX(), pz=p.getPlayerCellZ();
        int west=p.getCenterCellX()-p.getRadiusCells(), north=p.getCenterCellZ()-p.getRadiusCells();
        originX=Math.clamp(px-count/2,west,west+p.getGridWidth()-count);
        originZ=Math.clamp(pz-count/2,north,north+p.getGridWidth()-count);
        if (pinned && !visible(pinX,pinZ)) pinned=false;
        int cx=pinned?pinX:inside(mouseX,mouseY)?originX+(mouseX-gridLeft)/pitch:px;
        int cz=pinned?pinZ:inside(mouseX,mouseY)?originZ+(mouseY-gridTop)/pitch:pz;

        weather=AeroClientMod.getInstance().getLocalWeatherData().activePacket(minecraft.level);
        if (weather!=null && weather.getCellSizeBlocks()==p.getCellSizeBlocks()) {
            int period=WorldWrap.periodBlocks(p.getDimensionType())/p.getCellSizeBlocks();
            rainOffsetX=WorldWrap.nearest(weather.getOriginCellX(),west,period);
            rainOffsetZ=WorldWrap.nearest(weather.getOriginCellZ(),north,period);
        } else weather=null;

        int right=gridLeft+chartWidth, bottom=gridTop+side;
        g.fill(gridLeft-6,gridTop-36,right+6,bottom+19,PAPER);
        g.fill(gridLeft-6,gridTop-36,right+6,gridTop-35,0xFF61CEBB);
        g.drawString(font,title,gridLeft,gridTop-30,GOLD,false);
        String layer="Y "+(p.getVerticalBaseY()+p.getLayer()*p.getLayerHeightBlocks())+"   "+(p.getLayer()+1)+"/"+p.getActiveLayers()+"   PgUp / PgDn";
        g.drawString(font,layer,right-font.width(layer),gridTop-30,SUB,false);
        for (int i=0;i<FIELDS.length;i++) {
            int x=gridLeft+i*chartWidth/FIELDS.length, end=gridLeft+(i+1)*chartWidth/FIELDS.length;
            boolean active=field==FIELDS[i];
            boolean over=mouseX>=x && mouseX<end && mouseY>=gridTop-19 && mouseY<gridTop-3;
            g.fill(x,gridTop-19,end-1,gridTop-4,active?0xFF266C67:over?0xFF31515A:0xFF1D343C);
            Component name=label("tab."+FIELDS[i].name().toLowerCase(Locale.ROOT));
            String number=(i+1)+" ";
            if (font.width(name)+font.width(number)>end-x-4) number="";
            g.drawCenteredString(font,number+name.getString(),(x+end)/2,gridTop-15,active?INK:SUB);
        }
        for (int i=0;i<count;i++) for (int j=0;j<count;j++) {
            int x=originX+i-west, z=originZ+j-north;
            int left=gridLeft+i*pitch, top=gridTop+j*pitch;
            g.fill(left,top,left+pitch-(pitch>=10?1:0),top+pitch-(pitch>=10?1:0),color(p,x,z));
            if (pitch>=10 || ((i%2==0 && j%2==0) && pitch>=5)) {
                arrow(g,left+pitch/2,top+pitch/2,data.windX(p,x,z),data.windZ(p,x,z),pitch);
            }
        }
        // Keep a coastline on every chart, including a completely still wind field.
        for (int i=0;i<count;i++) for (int j=0;j<count;j++) {
            int x=originX+i-west,z=originZ+j-north;
            int left=gridLeft+i*pitch,top=gridTop+j*pitch;
            boolean water=data.surfaceClass(p,x,z)==0;
            if (i>0 && water!=(data.surfaceClass(p,x-1,z)==0)) g.fill(left-1,top,left,top+pitch,0xFF92ADA0);
            if (j>0 && water!=(data.surfaceClass(p,x,z-1)==0)) g.fill(left,top-1,left+pitch,top,0xFF92ADA0);
        }
        if (visible(px,pz)) {
            int x=gridLeft+(px-originX)*pitch+pitch/2, y=gridTop+(pz-originZ)*pitch+pitch/2;
            g.fill(x-2,y-2,x+3,y+3,0xFF23363F);
            g.fill(x-1,y-1,x+2,y+2,GOLD);
        }
        if (visible(cx,cz)) {
            int x=gridLeft+(cx-originX)*pitch, y=gridTop+(cz-originZ)*pitch;
            int color=pinned?GOLD:INK;
            g.hLine(x,x+pitch-1,y,color);
            g.hLine(x,x+pitch-1,y+pitch-1,color);
            g.vLine(x,y,y+pitch-1,color);
            g.vLine(x+pitch-1,y,y+pitch-1,color);
            details(g,p,cx-west,cz-north,gridLeft+side+9,gridTop,panel);
        } else g.drawString(font,label("outside"),gridLeft+side+9,gridTop+8,SUB,false);
        String zoom="− / +   "+(p.getCellSizeBlocks()*count)+" m   ↑ N";
        g.drawString(font,zoom,gridLeft,bottom+6,SUB,false);
        g.drawString(font,label(pinned?"unpin":"pin"),gridLeft+side+9,bottom+6,GOLD,false);
    }

    private boolean visible(int cx,int cz) {
        return cx>=originX && cx<originX+count && cz>=originZ && cz<originZ+count;
    }

    private void details(GuiGraphics g,AeroMesoscaleMapPacket p,int x,int z,int left,int top,int width) {
        int cell=p.getCellSizeBlocks();
        int cx=p.getCenterCellX()-p.getRadiusCells()+x, cz=p.getCenterCellZ()-p.getRadiusCells()+z;
        float u=data.windX(p,x,z), v=data.windZ(p,x,z);
        float speed=(float)Math.hypot(u,v);
        int dir=Math.floorMod((int)Math.round(Math.atan2(u,-v)*4/Math.PI),8);
        Component bearing=Component.translatable("message.aerodynamics4mc.wind_meter.direction."+(speed<.05?"calm":DIRECTIONS[dir]));
        // Keep course advice visible at default GUI scale on a 720p display.
        int footer = side>=212 ? 82 : side>=162 ? 48 : 26;
        int h = Math.clamp((side-footer-44)/4,16,30);
        g.drawString(font,label(pinned?"marked":cx==p.getPlayerCellX() && cz==p.getPlayerCellZ()?"here":"cursor"),left,top+1,GOLD,false);
        int period=WorldWrap.periodBlocks(p.getDimensionType());
        String pos=WorldWrap.nearest(cx*cell+cell/2,0,period)+"  /  "+WorldWrap.nearest(cz*cell+cell/2,0,period);
        g.drawString(font,pos,left,top+14,SUB,false);
        int line=top+30;
        g.drawString(font,format(speed)+" m/s  → "+bearing.getString(),left,line,INK,false);
        float rain=read(cx,cz,AeroLocalWeatherPacket.CH_PRECIPITATION);
        float cloud=read(cx,cz,AeroLocalWeatherPacket.CH_CLOUD_WATER);
        meter(g,left,line+h,width,"cloud",cloud,0xFFCCDDE7);
        meter(g,left,line+2*h,width,"rain",rain,0xFF60BEFF);
        meter(g,left,line+3*h,width,"humidity",data.humidity(p,x,z),0xFF66D7BE);
        g.drawString(font,label("lift"),left,line+4*h,SUB,false);
        String lift=format(data.lift(p,x,z));
        g.drawString(font,lift,left+width-font.width(lift),line+4*h,INK,false);
        if (side>=162) {
            int y=top+side-12;
            int material=data.surfaceClass(p,x,z);
            g.fill(left,y,left+8,y+8,surfaceColor(material));
            g.drawString(font,label("surface."+Math.min(material,5)),left+13,y,INK,false);
        }
        CourseWind route = null;
        if (side>=134) {
            int px=p.getPlayerCellX(), pz=p.getPlayerCellZ();
            int dx=cx-px, dz=cz-pz;
            int row=top+side-footer;
            if ((dx!=0 || dz!=0) && visible(px,pz)) {
                int fromX=px-p.getCenterCellX()+p.getRadiusCells();
                int fromZ=pz-p.getCenterCellZ()+p.getRadiusCells();
                route = CourseWind.read(fromX,fromZ,x,z,(i,j)->data.windX(p,i,j),(i,j)->data.windZ(p,i,j));
                double length=Math.hypot(dx,dz);
                int heading=Math.floorMod((int)Math.round(Math.atan2(dx,-dz)*4/Math.PI),8);
                Component target=Component.translatable("message.aerodynamics4mc.wind_meter.direction."+DIRECTIONS[heading]);
                g.drawString(font,label("course",target,Math.round(length*cell)),left,row,GOLD,false);
                g.drawString(font,label(route.advice()),left,row+13,route.caution()?0xFFFFB77E:INK,false);
            } else {
                g.drawString(font,label("flow"),left,row,INK,false);
                g.drawString(font,label("choose"),left,row+13,SUB,false);
            }
        }
        if (side>=212) {
            int y=top+side-46;
            g.hLine(left,left+width-1,y-7,0xFF315460);
            g.drawString(font,route==null ? label("cell",cell) : label("minimum",format((float)route.minimum())),left,y,SUB,false);
            g.drawString(font,label("player"),left,y+15,GOLD,false);
        }
    }

    private void meter(GuiGraphics g,int left,int top,int width,String name,float value,int tint) {
        String display=value<0?"—":Math.round(value*100)+"%";
        g.drawString(font,label(name),left,top,SUB,false);
        g.drawString(font,display,left+width-font.width(display),top,INK,false);
        g.fill(left,top+10,left+width,top+12,0xFF294650);
        if (value>0) g.fill(left,top+10,left+Math.round(value*width),top+12,tint);
    }

    private float read(int cx,int cz,int channel) {
        if (weather==null) return -1;
        int x=cx-rainOffsetX,z=cz-rainOffsetZ;
        if (x<0 || z<0 || x>=weather.getGridWidth() || z>=weather.getGridWidth()) return -1;
        return ClientLocalWeatherData.channelAt(weather,x,z,channel);
    }

    private int color(AeroMesoscaleMapPacket p,int x,int z) {
        return switch (field) {
            case WIND -> {
                float s=(float)Math.hypot(data.windX(p,x,z),data.windZ(p,x,z));
                int base=data.surfaceClass(p,x,z)==0?0xFF163345:0xFF32463C;
                int cold=mix(base,0xFF208985,s/1.4f);
                yield s>1.4f?mix(0xFF208985,0xFFCD753D,(s-1.4f)/3.3f):cold;
            }
            case RAIN -> {
                int cx=x+p.getCenterCellX()-p.getRadiusCells(),cz=z+p.getCenterCellZ()-p.getRadiusCells();
                float rain=read(cx,cz,AeroLocalWeatherPacket.CH_PRECIPITATION);
                float cloud=read(cx,cz,AeroLocalWeatherPacket.CH_CLOUD_WATER);
                if (rain<0) yield 0xFF272B32;
                int sky=mix(0xFF172D36,0xFF607582,cloud);
                yield mix(sky,0xFF1378F4,(float)Math.sqrt(rain)*1.5f);
            }
            case HUMIDITY -> mix(0xFF664A37,0xFF217794,data.humidity(p,x,z));
            case SURFACE -> surfaceColor(data.surfaceClass(p,x,z));
            case LIFT -> {
                float lift=data.lift(p,x,z);
                yield mix(0xFF1B3640,lift<0?0xFF36569B:0xFFAD663B,Math.abs(lift));
            }
        };
    }

    private static int surfaceColor(int terrain) {
        return switch (terrain) {
            case 0 -> 0xFF235780;
            case 1 -> 0xFF748547;
            case 2 -> 0xFF316951;
            case 3 -> 0xFF846A55;
            case 4 -> 0xFF91A6B5;
            default -> 0xFF39494B;
        };
    }

    private static int mix(int a,int b,float value) {
        float t=Math.clamp(value,0,1);
        int color=0xFF000000;
        for (int i=0;i<=16;i+=8) color|=Math.round(((a>>i)&255)*(1-t)+((b>>i)&255)*t)<<i;
        return color;
    }

    private void arrow(GuiGraphics g,int x,int y,float u,float v,int pixels) {
        double speed=Math.hypot(u,v);
        if (speed<.05) return;
        double length=Math.min(pixels*.37,2+Math.sqrt(speed)*pixels*.23);
        int dx=(int)Math.round(u*length/speed), dz=(int)Math.round(v*length/speed);
        int tint=speed<.2?0xFFA1BFC4:INK;
        drawLine(g,x-dx,y-dz,x+dx,y+dz,tint);
        double head=Math.max(1,length*.46)/speed;
        for (int sign=-1;sign<=1;sign+=2) {
            drawLine(g,x+dx,y+dz,x+dx-(int)Math.round((u+sign*.77*v)*head),
                    y+dz-(int)Math.round((v-sign*.77*u)*head),tint);
        }
    }

    private static String format(float value) { return String.format(Locale.ROOT,"%.2f",value); }

    private void drawLine(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        while (true) {
            graphics.fill(x0, y0, x0 + 1, y0 + 1, color);
            if (x0 == x1 && y0 == y1) {
                return;
            }
            int e2 = err * 2;
            if (e2 > -dy) {
                err -= dy;
                x0 += sx;
            }
            if (e2 < dx) {
                err += dx;
                y0 += sy;
            }
        }
    }
}
