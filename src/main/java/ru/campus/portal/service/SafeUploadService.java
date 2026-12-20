package ru.campus.portal.service;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SafeUploadService {
    public static final long MAX_BYTES=10L*1024*1024;
    private static final Map<String,String> TYPES=Map.of("pdf","application/pdf","txt","text/plain","png","image/png","jpg","image/jpeg","jpeg","image/jpeg","docx","application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    private final Path root;
    public SafeUploadService(@Value("${campus.upload-dir:./uploads}") String root){this.root=Path.of(root).toAbsolutePath().normalize();}

    public StoredFile store(MultipartFile file,String category){
        if(file==null||file.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Выберите непустой файл");
        if(file.getSize()>MAX_BYTES)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"Максимальный размер файла — 10 МБ");
        if(!List.of("assignments","submissions").contains(category))throw new IllegalArgumentException("Unknown storage category");
        String original=safeName(file.getOriginalFilename());int dot=original.lastIndexOf('.');if(dot<1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"У файла должно быть допустимое расширение");
        String ext=original.substring(dot+1).toLowerCase(Locale.ROOT);String expected=TYPES.get(ext);if(expected==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Этот тип файла запрещён");
        if(file.getContentType()==null||!expected.equalsIgnoreCase(file.getContentType().trim()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"MIME-тип не соответствует разрешённому для файла");
        try {
            byte[] header;try(InputStream in=file.getInputStream()){header=in.readNBytes(32);}
            validateMagic(ext,header,file);
            if("docx".equals(ext))validateDocx(file);
            String key=category+"/"+UUID.randomUUID()+"."+ext;Path target=resolve(key);if(!target.startsWith(root))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Некорректный путь файла");
            Files.createDirectories(target.getParent());try(InputStream in=file.getInputStream()){Files.copy(in,target);}
            return new StoredFile(key,original,expected,file.getSize());
        } catch(ResponseStatusException e){throw e;} catch(IOException e){throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Не удалось сохранить файл",e);}
    }
    public Path resolve(String storageKey){
        if(storageKey==null || !storageKey.matches("(assignments|submissions)/[a-f0-9-]{36}[.](pdf|txt|png|jpg|jpeg|docx)"))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Path path=root.resolve(storageKey);
        if(Files.isSymbolicLink(root)||Files.isSymbolicLink(path.getParent())||Files.isSymbolicLink(path))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return path;
    }
    public void delete(String storageKey){try{Files.deleteIfExists(resolve(storageKey));}catch(IOException ignored){}}
    private void validateMagic(String ext,byte[] b,MultipartFile file){
        boolean valid=switch(ext){case "pdf"->starts(b,"%PDF-");case "png"->b.length>=8&&(b[0]&255)==0x89&&b[1]==0x50&&b[2]==0x4e&&b[3]==0x47;case "jpg","jpeg"->b.length>=3&&(b[0]&255)==0xff&&(b[1]&255)==0xd8&&(b[2]&255)==0xff;case "docx"->b.length>=4&&b[0]=='P'&&b[1]=='K'&&b[2]==3&&b[3]==4;case "txt"->file.getContentType()!=null&&file.getContentType().toLowerCase(Locale.ROOT).startsWith("text/")&&!containsNul(b);default->false;};
        if(!valid)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Тип или содержимое файла не соответствует расширению");
    }
    private void validateDocx(MultipartFile file)throws IOException{boolean types=false,document=false;int entries=0;long total=0;try(ZipInputStream zip=new ZipInputStream(file.getInputStream())){ZipEntry e;while((e=zip.getNextEntry())!=null){if(++entries>1000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Слишком много элементов внутри DOCX");if(e.getName().startsWith("/")||e.getName().contains("../")||e.getName().contains("..\\"))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Некорректная структура DOCX");if(e.getName().equals("[Content_Types].xml"))types=true;if(e.getName().equals("word/document.xml"))document=true;byte[] buf=new byte[8192];int n;while((n=zip.read(buf))!=-1){total+=n;if(total>30L*1024*1024)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"Содержимое DOCX слишком велико после распаковки");}}}if(!types||!document)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Файл не является корректным документом DOCX");}
    private boolean starts(byte[] value,String prefix){byte[] p=prefix.getBytes(java.nio.charset.StandardCharsets.US_ASCII);if(value.length<p.length)return false;for(int i=0;i<p.length;i++)if(value[i]!=p[i])return false;return true;}
    private boolean containsNul(byte[] b){for(byte x:b)if(x==0)return true;return false;}
    private String safeName(String name){if(name==null||name.isBlank())return "file";String s=name.replace('\\','/');s=s.substring(s.lastIndexOf('/')+1).replaceAll("[\\p{Cntrl}]","").replaceAll("[^\\p{L}\\p{N}._ -]","_");return s.length()>200?s.substring(s.length()-200):s;}
    public record StoredFile(String storageKey,String originalName,String mimeType,long size){}
}
