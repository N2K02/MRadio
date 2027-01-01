//! Local M3U structure only. Return UTF-16 source spans, not copied names/URLs.
//! Android still verifies URI host/credentials and commits the entire batch.
const MAX_UNITS:usize=200000;
const MAX_ROWS:usize=501; // Preserve legacy ordered validation error before row limit.

fn space(c:u16)->bool {
    matches!(c,9..=13|28..=32|0x00a0|0x1680|0x2000..=0x200a|0x2028|0x2029|0x202f|0x205f|0x3000)
}
fn trim(text:&[u16],mut a:usize,mut b:usize)->(usize,usize) {
    while a<b && space(text[a]) {a+=1;}
    while a<b && space(text[b-1]) {b-=1;}
    (a,b)
}
fn extinf(s:&[u16])->bool {
    const TAG:&[u8]=b"#EXTINF:";
    s.len()>=TAG.len() && s[..TAG.len()].iter().zip(TAG).all(|(&c,&b)| {
        c==b as u16 || (b.is_ascii_alphabetic() && c==b.to_ascii_lowercase() as u16) ||
        (b==b'I' && matches!(c,0x130|0x131))
    })
}
fn scan(text:&[u16],out:&mut [i32]) -> usize {
    let mut cursor=usize::from(text.first()==Some(&0xfeff));
    let mut row=0;
    let mut name=None;
    while cursor<text.len() && row<MAX_ROWS && (row+1)*4<=out.len() {
        let begin=cursor;
        while cursor<text.len() && !matches!(text[cursor],10|13) {cursor+=1;}
        let (a,b)=trim(text,begin,cursor);
        if cursor<text.len() {
            let cr=text[cursor]==13; cursor+=1;
            if cr && text.get(cursor)==Some(&10) {cursor+=1;}
        }
        if extinf(&text[a..b]) {
            name=text[a..b].iter().position(|&c| c==44).and_then(|i|{
                let (x,y)=trim(text,a+i+1,b);
                (x<y).then_some((x,y.min(x+100)))
            });
        } else if a<b && text[a]!=35 {
            let (start,end)=name.take().map_or((-1,-1),|(x,y)|(x as i32,y as i32));
            out[row*4..row*4+4].copy_from_slice(&[start,end,a as i32,b as i32]);
            row+=1;
        }
    }
    row*4
}
#[no_mangle]
pub unsafe extern "C" fn mradio_playlist_scan(input:*const u16,len:usize,out:*mut i32,cap:usize)->i32 {
    if input.is_null()||out.is_null()||len>MAX_UNITS||cap!=MAX_ROWS*4 {return -1}
    // SAFETY: JNI owns distinct checked buffers of these lengths; read-only
    // input and exclusive output live only for this synchronous call.
    scan(unsafe{core::slice::from_raw_parts(input,len)},unsafe{core::slice::from_raw_parts_mut(out,cap)}) as i32
}
#[cfg(test)]
mod tests {
    use super::*;
    fn rows(input:&str)->Vec<(String,String)> {
        let chars:Vec<u16>=input.encode_utf16().collect();
        let mut out=[0;MAX_ROWS*4];let n=scan(&chars,&mut out);
        out[..n].chunks_exact(4).map(|r|{
            let name=if r[0]<0 {String::new()} else {String::from_utf16_lossy(&chars[r[0] as usize..r[1] as usize])};
            (name,String::from_utf16_lossy(&chars[r[2] as usize..r[3] as usize]))
        }).collect()
    }
    #[test] fn order_bom_crlf_unicode_and_comments() {
        assert_eq!(rows("\u{feff}#EXTM3U\r\n #exTınF:-1,  Café🧪\u{2000}\r#comment\n https://example.test/a \r\n#EXTINF:-1,\nhttps://example.test/b"),vec![
            ("Café🧪".into(),"https://example.test/a".into()),("".into(),"https://example.test/b".into())]);
        assert_eq!(rows("#EXTINF:-1,A\n#EXTINF:-1\nurl"),vec![("".into(),"url".into())]);
    }
    #[test] fn capped_and_invalid() {
        let r=rows(&"url\n".repeat(502));assert_eq!(r.len(),501);
        assert_eq!(rows("#comment\n").len(),0);
        assert_eq!(unsafe{mradio_playlist_scan(core::ptr::null(),0,core::ptr::null_mut(),0)},-1);
    }
    #[test] fn generated_spans_are_bounded() {
        let mut state=123u32;
        for n in 0..1000 {
            let data:Vec<u16>=(0..n).map(|_| {state=state.wrapping_mul(1664525).wrapping_add(1013904223);(state>>16) as u16}).collect();
            let mut out=[0;MAX_ROWS*4];let size=scan(&data,&mut out);
            for r in out[..size].chunks_exact(4) {
                assert!(r[2]>=0&&r[3]>r[2]&&(r[3] as usize)<=data.len());
                assert!(r[0]==-1&&r[1]==-1||r[0]>=0&&r[1]>r[0]&&r[1]-r[0]<=100&&r[1]<=r[2]);
            }
        }
    }
}
