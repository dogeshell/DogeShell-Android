package dev.dogeshell;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import androidx.core.graphics.PathParser;
import java.util.Locale;

/** Small monochrome line icons, drawn in a 24-unit coordinate space. */
final class WorkspaceIcon extends Drawable {
  final Path path;
  final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
  final int size;
  WorkspaceIcon(String label,int color,int size) {
    this.size=size;
    String key=label.toLowerCase(Locale.ROOT);
    String data;
    if(key.equals("files")||key.contains("folder")||key.contains("storage"))data="M3 7V5Q3 4 5 4H10L12 7H20Q21 7 21 9V19H3ZM3 9H21";
    else if(key.equals("contact us"))data="M3 4H21V16H10L5 20V16H3ZM7 9H17M7 12H13";
    else if(key.contains("notification")||key.contains("notice"))data="M4 17L6 14V10Q6 4 12 4Q18 4 18 10V14L20 17ZM10 20Q12 22 14 20";
    else if(key.equals("tools")||key.contains("studio"))data="M14 5Q17 2 21 4L17 8L19 10L22 7Q23 14 16 14L7 22L3 18L12 10Q11 7 14 5Z";
    else if(key.equals("style")||key.contains("theme")||key.contains("colors"))data="M12 3Q21 3 21 11Q21 15 16 15H14Q11 15 13 18Q15 22 10 21Q2 19 3 11Q3 4 12 3ZM7 10h1M10 7h1M15 7h1M17 10h1";
    else if(key.contains("lab"))data="M9 3H15M10 3V10L4 19Q3 21 6 21H18Q21 21 20 19L14 10V3M7 15H17";
    else if(key.contains("website")||key.contains("port"))data="M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12ZM3 12H21M12 3Q4 12 12 21Q20 12 12 3Z";
    else if(key.contains("vpn"))data="M12 3L20 6V12Q20 17 12 21Q4 17 4 12V6ZM9 11H15V15H9ZM10 11V9Q12 6 14 9V11";
    else if(key.contains("font"))data="M3 18L8 5L13 18M5 14H11M16 11Q22 9 21 14V18M21 14H18Q15 14 16 17Q18 20 21 16";
    else if(key.contains("keys")||key.contains("shortcut"))data="M2 6H22V18H2ZM5 10H6M9 10H10M13 10H14M17 10H18M6 14H18";
    else if(key.contains("end workspace"))data="M6 6H18V18H6Z";
    else if(key.contains("search"))data="M16 10A6 6 0 1 1 4 10A6 6 0 1 1 16 10ZM15 15L21 21";
    else if(key.contains("file")||key.contains("project"))data="M5 3H14L19 8V21H5ZM14 3V9H19M10 12L8 15L10 17M14 12L16 15L14 17";
    else if(key.contains("ai "))data="M6 6H18V18H6ZM9 9H15V15H9ZM9 3V6M15 3V6M9 18V21M15 18V21M3 9H6M18 9H21M3 15H6M18 15H21";
    else if(key.contains("package"))data="M12 2L21 7V17L12 22L3 17V7ZM3 7L12 12L21 7M12 12V22";
    else data="M3 5H21V19H3ZM7 9L10 12L7 15M13 15H17";
    path=PathParser.createPathFromPathData(data);
    pen.setColor(color);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1.65f);
    pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
    setBounds(0,0,size,size);
  }
  @Override public void draw(Canvas c){Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);c.drawPath(path,pen);c.restore();}
  @Override public int getIntrinsicWidth(){return size;}
  @Override public int getIntrinsicHeight(){return size;}
  @Override public void setAlpha(int alpha){pen.setAlpha(alpha);invalidateSelf();}
  @Override public void setColorFilter(ColorFilter f){pen.setColorFilter(f);invalidateSelf();}
  @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
