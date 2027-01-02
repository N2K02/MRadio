//! Original linked gain processor. A bounded direct PCM block and nine
//! scalar floats cross JNI; no allocation, retained pointers, audio capture,
//! thread, network, native handle or platform audio effects.
#![cfg_attr(feature="lean",no_std)]
#![deny(unsafe_op_in_unsafe_fn)]
mod playlist;
mod directory;
mod habits;
mod station_index;
const MAX_BYTES: usize=1_048_576;
const STATE: usize=9;
#[cfg(feature="lean")]
#[panic_handler]
fn panic(_: &core::panic::PanicInfo<'_>)->! {
    extern "C" {fn abort()->!;}
    unsafe {abort()}
}
// Pinned core can retain a personality relocation on Android even with
// panic=abort. This private static-link target must never unwind into JNI.
#[cfg(feature="lean")]
#[no_mangle]
pub extern "C" fn rust_eh_personality()->! {
    extern "C" {fn abort()->!;}
    // SAFETY: abort cannot return or unwind across the native boundary.
    unsafe {abort()}
}
fn valid(s:&[f32;STATE])->bool {
    s.iter().all(|n|n.is_finite()) &&
    (0.0..=1.0).contains(&s[0]) && (0.0..=4.0).contains(&s[1]) &&
    s[2..5].iter().all(|x|(0.0..=1.0).contains(x)) &&
    s[5..].iter().all(|x|(0.0..=1.0).contains(x))
}
#[inline]
fn sqrt(v:f32)->f32 {
    #[cfg(target_arch="x86_64")]
    {
        use core::arch::x86_64::{_mm_set_ss,_mm_sqrt_ss,_mm_cvtss_f32};
        // SAFETY: SSE is baseline on x86_64; single scalar lane only.
        unsafe { _mm_cvtss_f32(_mm_sqrt_ss(_mm_set_ss(v))) }
    }
    #[cfg(not(target_arch="x86_64"))]
    {
        extern "C" {fn sqrtf(v:f32)->f32;}
        // SAFETY: ordinary C libm sqrtf of a finite, positive scalar.
        unsafe {sqrtf(v)}
    }
}
fn clean(v:f32)->f32 {if v.is_finite(){v.clamp(-1.0,1.0)}else{0.0}}
fn gain(s:&mut [f32;STATE],l:f32,r:f32,enabled:bool)->f32 {
    let e=(l*l+r*r)*0.5;
    s[0]+=(e-s[0])*s[2];
    if s[0]>0.000025 {
        let target=(0.126/sqrt(s[0])).clamp(0.251,3.162);
        s[1]+=(target-s[1])*if target<s[1]{s[3]}else{s[4]};
    }
    let peak=l.abs().max(r.abs())*s[1];
    let target=if peak>0.98{0.98/peak}else{1.0};
    s[5]=if target<s[5]{target}else{s[5]+(target-s[5])*s[6]};
    s[8]=if enabled {(s[8]+s[7]).min(1.0)}else{(s[8]-s[7]).max(0.0)};
    if !enabled && s[8]<s[7]*0.001{s[8]=0.0;}
    let result=1.0+(s[1]*s[5]-1.0)*s[8];
    if !enabled && s[8]==0.0{s[0]=0.0;s[1]=1.0;s[5]=1.0;}
    result
}
// Dispatch once per block, not once per sample. Const parameters allow
// fixed-width loads and stores and eliminate format/channel branches in the
// hot loop. Keep arithmetic and gain state update order identical.
#[inline]
fn run_frames<const FRAME: usize, const CHANNELS: usize, const FLOAT: bool>(
    input: &[u8], output: &mut [u8], enabled: bool, s: &mut [f32;STATE],
) {
    let bytes = if FLOAT { 4 } else { 2 };
    let mut processed = 0;
    for (a,b) in input.chunks_exact(FRAME).zip(output.chunks_exact_mut(FRAME)) {
        if !enabled && s[8] == 0.0 { break; }
        processed += FRAME;
        let read = |at: usize| if FLOAT {
            clean(f32::from_ne_bytes([a[at],a[at+1],a[at+2],a[at+3]]))
        } else {
            i16::from_ne_bytes([a[at],a[at+1]]) as f32 / 32768.0
        };
        let l = read(0);
        let r = if CHANNELS == 1 { l } else { read(bytes) };
        let g = gain(s,l,r,enabled);
        if FLOAT {
            b[..4].copy_from_slice(&(l*g).to_ne_bytes());
            if CHANNELS == 2 { b[4..8].copy_from_slice(&(r*g).to_ne_bytes()); }
        } else {
            let q=|v:f32| ((v*32768.0) as i32).clamp(-32768,32767) as i16;
            b[..2].copy_from_slice(&q(l*g).to_ne_bytes());
            if CHANNELS == 2 { b[2..4].copy_from_slice(&q(r*g).to_ne_bytes()); }
        }
    }
    // Exact bypass after fade-out, including non-finite float bit patterns.
    output[processed..].copy_from_slice(&input[processed..]);
}
fn run(input:&[u8],output:&mut[u8],channels:usize,float:bool,enabled:bool,s:&mut[f32;STATE])->bool {
    if !(1..=2).contains(&channels)||input.len()!=output.len()||input.len()>MAX_BYTES||!valid(s){return false;}
    let bytes=if float{4}else{2}; let frame=bytes*channels;
    if input.len()%frame!=0{return false;}
    if !enabled && s[8] == 0.0 { output.copy_from_slice(input); return true; }
    match (channels,float) {
        (1,false) => run_frames::<2,1,false>(input,output,enabled,s),
        (2,false) => run_frames::<4,2,false>(input,output,enabled,s),
        (1,true) => run_frames::<4,1,true>(input,output,enabled,s),
        (2,true) => run_frames::<8,2,true>(input,output,enabled,s),
        _ => return false,
    }
    true
}
/// # Safety
/// JNI supplies non-overlapping readable input/writable output of len bytes
/// and its own aligned nine-float stack copy. No pointer is stored.
#[no_mangle]
pub unsafe extern "C" fn mradio_pcm_process(input:*const u8,output:*mut u8,len:usize,
    channels:u32,float:u8,enabled:u8,state:*mut f32)->u8 {
    if len>MAX_BYTES || input.is_null()||output.is_null()||state.is_null()||!state.is_aligned(){return 0;}
    let a=input as usize;let b=output as usize;
    let Some(a_end)=a.checked_add(len) else{return 0;};
    let Some(b_end)=b.checked_add(len) else{return 0;};
    if a<b_end && b<a_end {return 0;}
    let st=state as usize;
    let Some(st_end)=st.checked_add(STATE*4)else{return 0;};
    if (st<a_end&&a<st_end)||(st<b_end&&b<st_end){return 0;}
    let a=unsafe{core::slice::from_raw_parts(input,len)};
    let b=unsafe{core::slice::from_raw_parts_mut(output,len)};
    let s=unsafe{&mut *(state as *mut [f32;STATE])};
    run(a,b,channels as usize,float!=0,enabled!=0,s) as u8
}
#[cfg(test)]
mod tests{
    use super::*;
    fn state()->[f32;STATE]{[0.0,1.0,0.001,0.001,0.0001,1.0,0.001,0.1,1.0]}
    fn run_reference(input:&[u8],output:&mut[u8],channels:usize,float:bool,enabled:bool,s:&mut[f32;STATE])->bool {
        if !(1..=2).contains(&channels)||input.len()!=output.len()||input.len()>MAX_BYTES||!valid(s){return false;}
        let bytes=if float{4}else{2}; let frame=bytes*channels;
        if input.len()%frame!=0{return false;}
        for at in (0..input.len()).step_by(frame) {
            if !enabled && s[8]==0.0 {output[at..].copy_from_slice(&input[at..]);break;}
            let a=&input[at..at+frame];let b=&mut output[at..at+frame];
            let read=|at:usize| if float {
                clean(f32::from_ne_bytes([a[at],a[at+1],a[at+2],a[at+3]]))
            }else{i16::from_ne_bytes([a[at],a[at+1]]) as f32/32768.0};
            let l=read(0);let r=if channels==1{l}else{read(bytes)};
            let g=gain(s,l,r,enabled);
            let mut write=|at:usize,v:f32| {b[at..at+4].copy_from_slice(&v.to_ne_bytes());};
            if float {write(0,l*g);if channels==2{write(bytes,r*g);}}
            else {let q=|v:f32| ((v*32768.0) as i32).clamp(-32768,32767) as i16;
                b[..2].copy_from_slice(&q(l*g).to_ne_bytes());
                if channels==2{b[2..4].copy_from_slice(&q(r*g).to_ne_bytes());}}
        }
        true
    }
        #[test]fn specialized_frames_match_original_bits_and_state(){
        let mut rng=42u32;
        for channels in [1,2] {
            for float in [false,true] {
                for initial_mix in [0.0,0.35,1.0] {
                    let frame=channels*if float{4}else{2};
                    let data:Vec<u8>=(0..frame*500).map(|_|{
                        rng=rng.wrapping_mul(1664525).wrapping_add(1013904223);
                        (rng>>24) as u8
                    }).collect();
                    let mut a=state();a[8]=initial_mix;let mut b=a;
                    for enabled in [true,false,false,true,false] {
                        let mut expected=vec![0;data.len()];let mut actual=expected.clone();
                        assert!(run_reference(&data,&mut expected,channels,float,enabled,&mut a));
                        assert!(run(&data,&mut actual,channels,float,enabled,&mut b));
                        assert_eq!(expected,actual,"channels={channels} float={float} enabled={enabled}");
                        assert_eq!(a.map(f32::to_bits),b.map(f32::to_bits));
                    }
                }
            }
        }
    }
    #[test]fn malformed_does_not_mutate(){
        let mut s=state();let before=s;let mut out=[9u8;3];
        assert!(!run(&[1,2,3],&mut out,2,false,true,&mut s));
        assert_eq!(out,[9;3]);assert_eq!(s,before);
        s[0]=f32::NAN;assert!(!run(&[1,2],&mut out[..2],1,false,true,&mut s));
    }
    #[test]fn bypass_bit_exact_and_active_finite(){
        let i=[0u8,0,0xc0,0x7f,0,0,0x80,0x3f];
        let mut o=[0;8];let mut s=state();s[8]=0.0;
        assert!(run(&i,&mut o,1,true,false,&mut s));assert_eq!(i,o);
        assert!(run(&i,&mut o,1,true,true,&mut s));
        assert_eq!(&o[..4],&[0;4]);
        assert!(f32::from_ne_bytes(o[4..].try_into().unwrap()).is_finite());
    }
    #[test]fn exact_chunking_and_toggling(){
        let i:Vec<u8>=(0..1000).flat_map(|n|((n*41) as i16).to_ne_bytes()).collect();
        let mut o=vec![0;i.len()];let mut p=o.clone();let mut a=state();let mut b=a;
        assert!(run(&i,&mut o,2,false,false,&mut a));
        for (x,y) in i.chunks(40).zip(p.chunks_mut(40)){assert!(run(x,y,2,false,false,&mut b));}
        assert_eq!(o,p);assert_eq!(a,b);assert_eq!(b[8],0.0);
    }
}

// Emit an action for Media3 suppression transitions. A pause, a route
// restriction or a station change must never cause an unsolicited resume.
#[no_mangle]
pub extern "C" fn radio_focus_event(requested: u8, transient: u8, clear: u8, tracked: u8) -> i32 {
    match (requested, transient, clear, tracked) {
        (1, 1, 0, 0) => 1, // remember the first suppression timestamp
        (1, 1, 0, 1) => 2, // retain it
        (1, 0, 1, 1) => 3, // evaluate the existing live rejoin policy
        _ => 0, // disarm
    }
}

#[test]
fn transient_focus_requires_uninterrupted_intent() {
    assert_eq!(radio_focus_event(1, 1, 0, 0), 1);
    assert_eq!(radio_focus_event(1, 1, 0, 1), 2);
    assert_eq!(radio_focus_event(1, 0, 1, 1), 3);
    assert_eq!(radio_focus_event(0, 0, 1, 1), 0);
    assert_eq!(radio_focus_event(1, 0, 0, 1), 0);
    assert_eq!(radio_focus_event(1, 0, 1, 0), 0);
    assert_eq!(radio_focus_event(1, 1, 1, 1), 0);
}


// Media3 owns loading and audio. The native domain engine decides
// whether the bounded wait is over.
// -1 = start and clear timestamp, -2 = invalid input, >=0 = keep waiting.
#[no_mangle]
pub extern "C" fn radio_live_start(waiting: i64, now: i64, buffered_us: i64, required_ms: i64) -> i64 {
    if waiting < 0 || now < 0 || required_ms < 0 { return -2; }
    if buffered_us / 1000 >= required_ms { return -1; }
    let since = if waiting == 0 { now } else { waiting };
    if now - since >= required_ms { -1 } else { since }
}

#[no_mangle]
pub extern "C" fn radio_live_rejoin(paused_ms: i64, transient: u8) -> i32 {
    if transient > 1 { return -1; }
    (transient == 0 && paused_ms >= 30_000) as i32
}

#[cfg(test)]
mod live_admission_tests {
    use super::*;
    #[test]
    fn start_after_buffer_or_bounded_wait() {
        assert_eq!(radio_live_start(0,100,0,3000),100);
        assert_eq!(radio_live_start(100,3099,2_999_999,3000),100);
        assert_eq!(radio_live_start(100,3100,0,3000),-1);
        assert_eq!(radio_live_start(100,200,3_000_000,3000),-1);
        assert_eq!(radio_live_start(0,0,0,1),0);
        assert_eq!(radio_live_start(100,99,0,10),100);
        assert_eq!(radio_live_start(-1,100,0,10),-2);
        assert_eq!(radio_live_start(i64::MAX,0,0,10),i64::MAX);
    }
    #[test]
    fn only_non_transient_long_pauses_rejoin() {
        assert_eq!(radio_live_rejoin(-1,0),0);
        assert_eq!(radio_live_rejoin(29_999,0),0);
        assert_eq!(radio_live_rejoin(30_000,0),1);
        assert_eq!(radio_live_rejoin(i64::MAX,1),0);
        assert_eq!(radio_live_rejoin(30_000,2),-1);
    }
}


// Return exact UTF-16 source offsets for ASCII shared text. Non-ASCII uses
// the platform regex so Unicode case-folding semantics are never approximated.
// -1: no match, -2: managed fallback. No URL/intent authorization is done here.
const SHARED_TEXT_LIMIT:usize=65_536;
fn shared_link(text:&[u16],kind:u8)->i64{
    if text.len()>SHARED_TEXT_LIMIT || kind>1 || text.iter().any(|&c|c>127){return -2;}
    let matches=|at:usize,prefix:&[u8]|{
        text.get(at..at+prefix.len()).map_or(false,|s|
            s.iter().zip(prefix).all(|(&a,&b)|(a as u8).eq_ignore_ascii_case(&b)))
    };
    let stop=|c:u16|matches!(c,9..=13|32|60|62|34|39|96);
    for start in 0..text.len(){
        let prefix=if kind==1{
            if matches(start,b"mradio://open?"){14}else{continue}
        }else if matches(start,b"https://"){8}else if matches(start,b"http://"){7}else{continue};
        let first=start+prefix;
        if first==text.len()||stop(text[first]){continue;}
        let mut end=first+1;
        while end<text.len()&&!stop(text[end]){end+=1;}
        while end>first&&matches!(text[end-1],46|44|41|93|125){end-=1;}
        return ((start as i64)<<32)|(end as i64);
    }
    -1
}

/// SAFETY: synchronous JNI string borrow of exactly len UTF-16 code units.
#[no_mangle]
pub unsafe extern "C" fn radio_shared_link(text:*const u16,len:usize,kind:u8)->i64{
    if text.is_null()||!text.is_aligned()||len>SHARED_TEXT_LIMIT{return -2;}
    shared_link(unsafe{core::slice::from_raw_parts(text,len)},kind)
}

#[cfg(test)]
mod shared_link_tests{
    use super::*;
    fn scan(s:&str,kind:u8)->Option<String>{
        let v:Vec<u16>=s.encode_utf16().collect();
        let p=shared_link(&v,kind);
        if p<0{return None;}
        Some(String::from_utf16(&v[(p>>32) as usize..(p&0xffffffff) as usize]).unwrap())
    }
    #[test]fn shared_link_matches_first_case_insensitive_prefix_and_trims(){
        assert_eq!(scan("text HTTPs://a.invalid/x?x=1,). next",0).as_deref(),Some("HTTPs://a.invalid/x?x=1"));
        assert_eq!(scan("http:// <HTTPS://b.invalid>",0).as_deref(),Some("HTTPS://b.invalid"));
        assert_eq!(scan("MRADIO://OPEN?url=abc]",1).as_deref(),Some("MRADIO://OPEN?url=abc"));
        assert_eq!(scan("mradio://open?",1),None);
        assert_eq!(scan("http://.",0).as_deref(),Some("http://"));
        assert_eq!(scan("http://x\u{b}y",0).as_deref(),Some("http://x"));
    }
    #[test]fn bounds_and_unicode_return_fallback(){
        assert_eq!(shared_link(&[0x0130],1),-2);
        assert_eq!(shared_link(&[0xd800],0),-2);
        assert_eq!(shared_link(&[],0),-1);
        assert_eq!(shared_link(&[],2),-2);
        assert_eq!(shared_link(&vec![32;SHARED_TEXT_LIMIT+1],0),-2);
    }
}
