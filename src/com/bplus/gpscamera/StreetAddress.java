package com.bplus.gpscamera;
import android.location.Address;
import java.util.regex.*;
final class StreetAddress {
 final String street,neighborhood,city,roadCode,postcode;
 StreetAddress(String street,String neighborhood,String city,String roadCode){this(street,neighborhood,city,roadCode,null);}
 private StreetAddress(String street,String neighborhood,String city,String roadCode,String postcode){this.street=street;this.neighborhood=neighborhood;this.city=city;this.roadCode=roadCode;this.postcode=postcode;}
 static StreetAddress from(Address a){String street=usable(a.getThoroughfare());String code=null;if(street!=null){Matcher m=Pattern.compile("(?iu)(?:^|[ (،,·])((?:route|highway|طريق)\\s+[A-Z]?[0-9]{1,6}|[A-Z]{1,3}[ -]?[0-9]{1,6})(?=$|[ )،,·])").matcher(street);if(m.find())code=m.group(1);}
  if(code!=null){String stripped=street.replace(code,"").replaceAll("^[\\s(،,·)]+|[\\s(،,·)]+$","");if(!stripped.isEmpty())street=stripped;}
  return new StreetAddress(street,usable(a.getSubLocality()),usable(a.getLocality()),code,usable(a.getPostalCode()));
 }
 static StreetAddress localized(Address a,java.util.Locale requested){
  if(a==null||a.getLocale()==null||!requested.getLanguage().equals(a.getLocale().getLanguage()))return null;
  StreetAddress raw=from(a);if(!matchingScript(raw.street,requested))return null;
  return new StreetAddress(raw.street,matchingScript(raw.neighborhood,requested)?raw.neighborhood:null,matchingScript(raw.city,requested)?raw.city:null,raw.roadCode,raw.postcode);
 }
 static String fullLine(Address candidate,java.util.Locale requested){
  if(candidate==null||candidate.getLocale()==null||!requested.getLanguage().equals(candidate.getLocale().getLanguage())||candidate.getMaxAddressLineIndex()<0)return null;
  String line=usable(candidate.getAddressLine(0));return matchingScript(line,requested)?line:null;
 }
 private static boolean matchingScript(String value,java.util.Locale requested){
  if(value==null)return false;Character.UnicodeScript wanted="ar".equals(requested.getLanguage())?Character.UnicodeScript.ARABIC:Character.UnicodeScript.LATIN;
  return value.codePoints().anyMatch(cp->Character.isLetter(cp)&&Character.UnicodeScript.of(cp)==wanted);
 }
 static String usable(String s){return s==null||s.trim().isEmpty()?null:s.trim();}
 String label(int style){if(street==null)return null;switch(style){case 4:java.util.LinkedHashSet<String> parts=new java.util.LinkedHashSet<>();parts.add(street);if(neighborhood!=null)parts.add(neighborhood);if(postcode!=null||city!=null)parts.add(postcode==null?city:city==null?postcode:postcode+" "+city);return String.join(", ",parts);case 1:return join(neighborhood,street);case 2:return roadCode==null||street.contains(roadCode)?street:join(roadCode,street);case 3:return join(join(city,neighborhood),street);default:return street;}}
 private static String join(String a,String b){return a==null?b:b==null||a.equals(b)?a:a+" · "+b;}
}
