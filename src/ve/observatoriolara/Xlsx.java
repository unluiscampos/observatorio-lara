package ve.observatoriolara.app;
import org.json.*;import java.io.*;import java.util.zip.*;
final class Xlsx{
 static final String NS="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
 static String esc(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&apos;").replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]","");}
 static void entry(ZipOutputStream z,String name,String value)throws Exception{z.putNextEntry(new ZipEntry(name));z.write(value.getBytes("UTF-8"));z.closeEntry();}
 static String cell(String v){return "<c t=\"inlineStr\"><is><t xml:space=\"preserve\">"+esc(v)+"</t></is></c>";}
 static String numeric(double d){return Double.isFinite(d)?"<c><v>"+Double.toString(d)+"</v></c>":cell("");}
 static void write(OutputStream out,JSONArray rows)throws Exception{
 try(ZipOutputStream z=new ZipOutputStream(out)){
 entry(z,"[Content_Types].xml","<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>");
 entry(z,"_rels/.rels","<?xml version=\"1.0\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
 entry(z,"xl/workbook.xml","<?xml version=\"1.0\"?><workbook xmlns=\""+NS+"\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Histórico\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
 entry(z,"xl/_rels/workbook.xml.rels","<?xml version=\"1.0\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>");
 StringBuilder s=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\""+NS+"\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols><col min=\"1\" max=\"1\" width=\"19\" customWidth=\"1\"/><col min=\"2\" max=\"2\" width=\"29\" customWidth=\"1\"/><col min=\"3\" max=\"8\" width=\"17\" customWidth=\"1\"/><col min=\"9\" max=\"9\" width=\"55\" customWidth=\"1\"/></cols><sheetData><row>");
 for(String h:new String[]{"Indicador","Fecha/hora Venezuela","Valor","Unidad","Granularidad","Humedad (%)","Sensación (°C)","Código clima","Fuente"})s.append(cell(h));s.append("</row>");
 for(int j=0;j<rows.length();j++){JSONObject x=rows.getJSONObject(j),d=x.optJSONObject("details");String m=x.optString("metric");s.append("<row>").append(cell(m)).append(cell(x.optString("local_time",x.optString("observed_at")))).append(numeric(x.optDouble("value"))).append(cell(m.equals("weather")?"°C":"VES")).append(cell(x.optString("grain"))).append(numeric(d==null?Double.NaN:d.optDouble("humidity"))).append(numeric(d==null?Double.NaN:d.optDouble("feels"))).append(numeric(d==null?Double.NaN:d.optDouble("code"))).append(cell(x.optString("source"))).append("</row>");}
 s.append("</sheetData><autoFilter ref=\"A1:I").append(rows.length()+1).append("\"/></worksheet>");entry(z,"xl/worksheets/sheet1.xml",s.toString());}
 }
}
