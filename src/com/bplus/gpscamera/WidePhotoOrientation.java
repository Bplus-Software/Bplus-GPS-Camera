package com.bplus.gpscamera;

/** Camera2 may rotate JPEG pixels, tag them, or on a mismatched HAL do both. */
final class WidePhotoOrientation {
 private WidePhotoOrientation(){}
 static int requestDegrees(int sensor,int display){return Math.floorMod(sensor-display,360);}
 static boolean swapsAxes(int exif){return exif>=5&&exif<=8;}
 static int forAngle(int angle){switch(Math.floorMod(angle,360)){case 90:return 6;case 180:return 3;case 270:return 8;default:return 1;}}
 static int validTag(int exif){return exif>=1&&exif<=8?exif:1;}
 static int effectiveExif(int width,int height,int tag,int requested){
  if(width<1||height<1)return validTag(tag);
  if(width==height)return validTag(tag);
  int angle=Math.floorMod(requested,360),exif=validTag(tag);
  boolean targetPortrait=angle==90||angle==270,storedPortrait=height>width;
  if(storedPortrait==targetPortrait){
   // The pixel axes already agree with the requested output. Never apply a second quarter-turn.
   return swapsAxes(exif)?(targetPortrait?1:forAngle(angle)):exif;
  }
  if(targetPortrait){
   // The tested Camera2 stream is natively landscape. Correct its quarter-turn using the same
   // rear-sensor/display mapping used for the still request, including reverse portrait.
   return forAngle(angle);
  }
  // A transposed driver bitmap can be recovered with the supplied quarter-turn. With no tag
  // its direction is unknowable, so do not guess or silently produce a sideways stamped photo.
  return swapsAxes(exif)?exif:0;
 }
}
