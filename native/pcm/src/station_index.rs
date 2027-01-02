//! Bounded ASCII tag index for local station filtering. Unicode uses the
//! exact managed locale/case behavior. Native returns only stable indexes.
const MAX_ROWS:usize=4096;
const MAX_UNITS:usize=1_048_576;
fn supported(c:u16)->bool{matches!(c,9..=13|32..=126)}
fn ws(c:u16)->bool{matches!(c,9..=13|32)}
fn fold(c:u16)->u16{if (65..=90).contains(&c){c+32}else{c}}
fn tag_matches(tags:&[u16],genre:&[u16])->bool{
    // Tags are trimmed, so a nonempty genre with whitespace at either edge
    // cannot match. Empty genres still match empty or all-whitespace tags.
    if genre.first().is_some_and(|&c|ws(c))||genre.last().is_some_and(|&c|ws(c)){return false;}
    tags.split(|&c|c==44).any(|p|{
        let start=p.iter().position(|&c|!ws(c)).unwrap_or(p.len());
        let remaining=&p[start..];
        if remaining.len()<genre.len(){return false;}
        let (prefix,suffix)=remaining.split_at(genre.len());
        // Reject mismatching prefixes before walking trailing whitespace.
        prefix.iter().zip(genre).all(|(&a,&b)|fold(a)==fold(b))&&suffix.iter().all(|&c|ws(c))
    })
}
fn filter(tags:&[u16],offsets:&[i32],exclude:&[i32],genre:&[u16],out:&mut[i32])->Option<usize>{
    let n=exclude.len();
    if n>MAX_ROWS||tags.len()>MAX_UNITS||offsets.len()!=n+1||out.len()<n||genre.len()>128||
       offsets.first()!=Some(&0)||offsets.last()!=Some(&(tags.len() as i32))||
       offsets.windows(2).any(|p|p[0]<0||p[1]<p[0])||exclude.iter().any(|&v|v!=0&&v!=1)||
       !genre.iter().chain(tags).all(|&c|supported(c)){return None;}
    let mut used=0;
    for i in 0..n{
        if exclude[i]==0&&tag_matches(&tags[offsets[i] as usize..offsets[i+1] as usize],genre){
            out[used]=i as i32;used+=1;
        }
    }
    Some(used)
}
/// # Safety
/// Aligned, nonoverlapping input/output with stated capacities. No state kept.
#[no_mangle]
pub unsafe extern "C" fn mradio_station_filter(tags:*const u16,len:usize,offsets:*const i32,
    exclude:*const i32,n:usize,genre:*const u16,genre_len:usize,out:*mut i32)->i32{
    if n>MAX_ROWS||len>MAX_UNITS||genre_len>128||tags.is_null()||offsets.is_null()||exclude.is_null()||genre.is_null()||out.is_null()||
       !tags.is_aligned()||!offsets.is_aligned()||!exclude.is_aligned()||!genre.is_aligned()||!out.is_aligned(){return -1;}
    let tags=unsafe{core::slice::from_raw_parts(tags,len)};
    let offsets=unsafe{core::slice::from_raw_parts(offsets,n+1)};
    let exclude=unsafe{core::slice::from_raw_parts(exclude,n)};
    let genre=unsafe{core::slice::from_raw_parts(genre,genre_len)};
    let output=unsafe{core::slice::from_raw_parts_mut(out,n)};
    filter(tags,offsets,exclude,genre,output).map_or(-1,|v|v as i32)
}
#[cfg(test)]
mod tests{
 use super::*;
 fn reference(tags:&[u16],genre:&[u16])->bool{
    tags.split(|&c|c==44).any(|p|{
        let start=p.iter().position(|&c|!ws(c)).unwrap_or(p.len());
        let end=p.iter().rposition(|&c|!ws(c)).map_or(start,|i|i+1);
        let s=&p[start..end];
        s.len()==genre.len()&&s.iter().zip(genre).all(|(&a,&b)|fold(a)==fold(b))
    })
 }
 #[test]fn prefix_matching_preserves_trimmed_tag_semantics(){
    let alphabet=[9u16,32,44,65,97,66];
    let genres=["","a","A","b","aB"," a","a "," ","a b",",","a,b","\t"];
    for len in 0..=5 {
        for mut value in 0..alphabet.len().pow(len as u32) {
            let mut tags=vec![0u16;len];
            for c in &mut tags {*c=alphabet[value%alphabet.len()];value/=alphabet.len();}
            for g in genres {
                let genre:Vec<u16>=g.encode_utf16().collect();
                assert_eq!(tag_matches(&tags,&genre),reference(&tags,&genre),"{tags:?} {g:?}");
            }
        }
    }
    let mut long=vec![32u16;MAX_UNITS];
    long[0]=66;
    assert!(!tag_matches(&long,&[65]));
    assert!(tag_matches(&long,&[66]));
 }
 #[test]fn stable_tags_and_case(){
    let tags:Vec<u16>=" News, jazzJAZZblues".encode_utf16().collect();
    let offsets=[0,11,15,tags.len() as i32];
    let mut out=[0;3];let genre:Vec<u16>="jAzZ".encode_utf16().collect();
    let n=filter(&tags,&offsets,&[0,0,1],&genre,&mut out).unwrap();
    assert_eq!(&out[..n],&[0,1]);
    assert_eq!(filter(&[233],&[0,1],&[0],&genre,&mut out),None);
    assert_eq!(filter(&tags,&[0,999,1,tags.len() as i32],&[0,0,0],&genre,&mut out),None);
 }
}
