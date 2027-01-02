//! Strict bounded JSON record array index. Other JSON dialects use managed
//! JSONArray, preserving the existing Android parser's compatibility.
const MAX_TEXT:usize=2*1024*1024;
const MAX_RECORDS:usize=4096;
const MAX_DEPTH:usize=64;
struct Reader<'a>{s:&'a [u16],i:usize}
impl Reader<'_>{
    fn peek(&self)->Option<u16>{self.s.get(self.i).copied()}
    fn take(&mut self,c:u8)->bool{if self.peek()==Some(u16::from(c)){self.i+=1;true}else{false}}
    fn ws(&mut self){while matches!(self.peek(),Some(9|10|13|32)){self.i+=1;}}
    fn string(&mut self)->Option<()>{self.string_flags().map(|_|())}
    // Validate and detect escapes in the same pass; spans are UTF-16 offsets.
    fn string_flags(&mut self)->Option<bool>{
        if !self.take(b'"'){return None;}
        let mut escaped=false;
        loop {
            match self.peek()? {
                34=>{self.i+=1;return Some(escaped);}
                0..=31=>return None,
                92=>{
                    escaped=true;
                    self.i+=1;
                    match self.peek()?{
                        34|47|92|98|102|110|114|116=>self.i+=1,
                        117=>{self.i+=1;for _ in 0..4{if !matches!(self.peek(),Some(48..=57|65..=70|97..=102)){return None;}self.i+=1;}}
                        _=>return None,
                    }
                }
                _=>self.i+=1,
            }
        }
    }
    fn digits(&mut self)->bool{
        let a=self.i;
        while matches!(self.peek(),Some(48..=57)){self.i+=1;}
        self.i>a
    }
    fn number(&mut self)->Option<()>{
        let start=self.i;
        self.take(b'-');
        if !self.take(b'0'){
            if !matches!(self.peek(),Some(49..=57))||!self.digits(){return None;}
        }
        if self.take(b'.')&&!self.digits(){return None;}
        if self.i-start>32{return None;}
        if self.take(b'e')||self.take(b'E'){
            if !self.take(b'+'){self.take(b'-');}
            let a=self.i;
            if !self.digits()||self.i-a>3{return None;}
            let mut exponent=0;
            for &d in &self.s[a..self.i]{exponent=exponent*10+usize::from(d-48);}
            if exponent>270{return None;}
        }
        Some(())
    }
    fn literal(&mut self,s:&[u8])->Option<()>{
        for &c in s{if !self.take(c){return None;}}
        Some(())
    }
    fn value(&mut self,depth:usize)->Option<()>{
        if depth>MAX_DEPTH{return None;}
        self.ws();
        match self.peek()?{
            34=>self.string(),
            123=>self.container(true,depth),
            91=>self.container(false,depth),
            116=>self.literal(b"true"),102=>self.literal(b"false"),
            110=>self.literal(b"null"),
            45|48..=57=>self.number(),
            _=>None,
        }
    }
    fn container(&mut self,object:bool,depth:usize)->Option<()>{
        let (open,close)=if object{(b'{',b'}')}else{(b'[',b']')};
        if !self.take(open){return None;}
        self.ws();if self.take(close){return Some(());}
        let mut keys=[(0usize,0usize);64];let mut used=0;
        loop{
            self.ws();
            if object {
                let a=self.i+1;let escaped=self.string_flags()?;let b=self.i-1;
                // Escaped keys and repeated keys receive platform parsing.
                if used==keys.len()||escaped||keys[..used].iter().any(|&(x,y)|self.s[x..y]==self.s[a..b]){return None;}
                keys[used]=(a,b);used+=1;
                self.ws();if !self.take(b':'){return None;}
            }
            self.value(depth+1)?; self.ws();
            if self.take(close){return Some(());}
            if !self.take(b','){return None;}
        }
    }
}
fn scan(s:&[u16],out:&mut[i32])->Option<usize>{
    let mut r=Reader{s,i:0};r.ws();if !r.take(b'['){return None;}
    r.ws();let mut count=0;
    if !r.take(b']'){
        loop{
            r.ws();let a=r.i;
            if r.peek()!=Some(123)||count>=MAX_RECORDS{return None;}
            r.value(1)?;
            out.get_mut(count*2..count*2+2)?.copy_from_slice(&[a as i32,r.i as i32]);
            count+=1;r.ws();
            if r.take(b']'){break;}
            if !r.take(b','){return None;}
        }
    }
    r.ws();if r.i!=s.len(){return None;}Some(count*2)
}
// The directory only needs these ten scalar fields for station selection.
// Other fields are still completely validated. Escaped/duplicate keys,
// nested records or excessive field counts use the original whole JSON path.
const KEYS: [&[u8];10]=[b"stationuuid",b"name",b"url",b"url_resolved",b"favicon",
    b"tags",b"countrycode",b"state",b"lastcheckok",b"bitrate"];
const PROJECTION_STRIDE:usize=1+KEYS.len()*2;
fn field_name(key:&[u16],name:&[u8])->bool {
    key.len()==name.len() && key.iter().zip(name).all(|(&c,&n)|c==u16::from(n))
}
// Exact canonical JSON integers only; coercions and out-of-range values
// deliberately go through the platform JSON parser.
fn scalar_int(s:&[u16])->Option<i32>{
    let negative=s.first()==Some(&45);
    let digits=if negative{&s[1..]}else{s};
    if digits.is_empty()||digits.len()>10{return None;}
    let mut value=0i64;
    for &c in digits{
        if !(48..=57).contains(&c){return None;}
        value=value*10+i64::from(c-48);
    }
    i32::try_from(if negative{-value}else{value}).ok()
}
fn projected(s:&[u16],out:&mut[i32])->Option<usize> {
    let mut r=Reader{s,i:0};r.ws();if !r.take(b'['){return None;}
    r.ws();let mut count=0;
    if !r.take(b']') {
        loop {
            r.ws();let row=out.get_mut(count*PROJECTION_STRIDE..(count+1)*PROJECTION_STRIDE)?;
            if !r.take(b'{'){return None;}
            row.fill(0);
            r.ws();let mut unknown=[(0usize,0usize);64];let mut unknown_count=0;let mut keys=0;let mut mask=0i32;
            if !r.take(b'}') {
                loop {
                    r.ws();let start=r.i;let escaped_key=r.string_flags()?;let end=r.i;
                    let key=&s[start+1..end-1];
                    if escaped_key||keys==64{return None;}
                    let field=KEYS.iter().position(|name|field_name(key,name));
                    // Recognized fields already have a presence bit. Compare
                    // only unrecognized keys with other unrecognized keys.
                    if let Some(index)=field {
                        if mask&(1<<index)!=0{return None;}
                    }else{
                        if unknown[..unknown_count].iter().any(|&(a,b)|s[a..b]==*key){return None;}
                        unknown[unknown_count]=(start+1,end-1);unknown_count+=1;
                    }
                    keys+=1;
                    r.ws();if !r.take(b':'){return None;}r.ws();
                    // Preserve full Android/Maven JSON behavior for complex
                    // values; common station directory fields are scalar.
                    if matches!(r.peek(),Some(91|123)){return None;}
                    let value=r.i;
                    let escaped_value=if r.peek()==Some(34){r.string_flags()?}else{r.value(1)?;false};
                    if let Some(field)=field {
                        let at=1+field*2;
                        if field<8{
                            if s[value]!=34{return None;}
                            row[at]=value as i32;row[at+1]=r.i as i32;
                            if escaped_value{mask|=1<<(10+field);}
                        }else{
                            row[at]=scalar_int(&s[value..r.i])?;
                        }
                        mask|=1<<field;
                    }
                    r.ws();if r.take(b'}'){break;}if !r.take(b','){return None;}
                }
            }
            row[0]=mask;count+=1;r.ws();
            if r.take(b']'){break;}if !r.take(b','){return None;}
        }
    }
    r.ws();if r.i!=s.len(){return None;}Some(count*PROJECTION_STRIDE)
}
/// Bounded projection is for scalar station directory metadata only.
#[no_mangle]
pub unsafe extern "C" fn mradio_directory_project(s:*const u16,n:usize,out:*mut i32,cap:usize)->i32{
    if s.is_null()||out.is_null()||n>MAX_TEXT||cap>512*PROJECTION_STRIDE{return -1;}
    let s=unsafe{core::slice::from_raw_parts(s,n)};
    let out=unsafe{core::slice::from_raw_parts_mut(out,cap)};
    projected(s,out).map_or(-1,|v|v as i32)
}
/// Caller owns valid non-overlapping bounded input and output arrays.
#[no_mangle]
pub unsafe extern "C" fn mradio_directory_scan(s:*const u16,n:usize,out:*mut i32,cap:usize)->i32{
    if s.is_null()||out.is_null()||n>MAX_TEXT||cap>MAX_RECORDS*2{return -1;}
    let s=unsafe{core::slice::from_raw_parts(s,n)};
    let out=unsafe{core::slice::from_raw_parts_mut(out,cap)};
    scan(s,out).map_or(-1,|v|v as i32)
}
#[cfg(test)]
mod tests{
    use super::*;
    fn run(s:&str)->Option<Vec<i32>>{let mut o=vec![0;MAX_RECORDS*2];let n=scan(&s.encode_utf16().collect::<Vec<_>>(),&mut o)?;o.truncate(n);Some(o)}
    #[test]fn full_strict_record_index(){
        let s=r#" [ {"name":"Café🧪","a":[true,false,null,-12.5e+1],"obj":{"k":"\\\"[]"}}, {} ] "#;
        let o=run(s).unwrap();let units=s.encode_utf16().collect::<Vec<_>>();
        assert_eq!(o.len(),4);assert_eq!(String::from_utf16(&units[o[2] as usize..o[3] as usize]).unwrap(),"{}");
        assert_eq!(run(" [] "),Some(vec![]));
    }
    fn projected_reference(s:&[u16],out:&mut[i32])->Option<usize> {
        let mut r=Reader{s,i:0};r.ws();if !r.take(b'['){return None;}
        r.ws();let mut count=0;
        if !r.take(b']') {
            loop {
                r.ws();let row=out.get_mut(count*PROJECTION_STRIDE..(count+1)*PROJECTION_STRIDE)?;
                if !r.take(b'{'){return None;}
                row.fill(0);
                r.ws();let mut seen=[(0usize,0usize);64];let mut keys=0;let mut mask=0i32;
                if !r.take(b'}') {
                    loop {
                        r.ws();let start=r.i;let escaped_key=r.string_flags()?;let end=r.i;
                        let key=&s[start+1..end-1];
                        if escaped_key||keys==seen.len()||seen[..keys].iter().any(|&(a,b)|s[a..b]==*key){return None;}
                        seen[keys]=(start+1,end-1);keys+=1;
                        r.ws();if !r.take(b':'){return None;}r.ws();
                        // Preserve full Android/Maven JSON behavior for complex
                        // values; common station directory fields are scalar.
                        if matches!(r.peek(),Some(91|123)){return None;}
                        let value=r.i;
                        let escaped_value=if r.peek()==Some(34){r.string_flags()?}else{r.value(1)?;false};
                        if let Some(field)=KEYS.iter().position(|name|field_name(key,name)) {
                            let at=1+field*2;
                            if field<8{
                                if s[value]!=34{return None;}
                                row[at]=value as i32;row[at+1]=r.i as i32;
                                if escaped_value{mask|=1<<(10+field);}
                            }else{
                                row[at]=scalar_int(&s[value..r.i])?;
                            }
                            mask|=1<<field;
                        }
                        r.ws();if r.take(b'}'){break;}if !r.take(b','){return None;}
                    }
                }
                row[0]=mask;count+=1;r.ws();
                if r.take(b']'){break;}if !r.take(b','){return None;}
            }
        }
        r.ws();if r.i!=s.len(){return None;}Some(count*PROJECTION_STRIDE)
    }
        #[test]fn projected_known_mask_matches_original_duplicate_scan(){
        for count in 0..=65 {
            let mut entries=Vec::new();
            for i in 0..count {
                entries.push(if i<10{
                    let name=core::str::from_utf8(KEYS[i]).unwrap();
                    if i<8{format!("\"{name}\":\"station {i}\"")}else{format!("\"{name}\":{i}")}
                }else{format!("\"unknown_{i}\":null")});
            }
            for variant in 0..4{
                let mut fields=entries.clone();
                if variant==1{fields.reverse();}
                if variant==2&&!fields.is_empty(){fields.push(fields[0].clone());}
                if variant==3&&fields.len()>10{fields.push(fields[10].clone());}
                let input=format!("[{{{}}}]",fields.join(","));
                let units:Vec<_>=input.encode_utf16().collect();
                let mut expected=[-1;PROJECTION_STRIDE];let mut actual=expected;
                let want=projected_reference(&units,&mut expected);
                let got=projected(&units,&mut actual);
                assert_eq!(got,want,"{input}");
                if got.is_some(){assert_eq!(actual,expected);}
            }
        }
        for input in [r#"[{"name":"a","name":"b"}]"#,r#"[{"x":0,"name":"a","x":1}]"#,r#"[{"\u006eame":"a"}]"#,r#"[{"name":"a"},{"name":"b"}]"#] {
            let units:Vec<_>=input.encode_utf16().collect();
            let mut expected=[-1;2*PROJECTION_STRIDE];let mut actual=expected;
            let want=projected_reference(&units,&mut expected);
            assert_eq!(projected(&units,&mut actual),want);
            if want.is_some(){assert_eq!(actual,expected);}
        }
    }
    #[test]fn projection_preserves_requested_scalar_fields() {
        let s:Vec<_>=r#"[{"ignored":"mass","name":"Café","bitrate":128,"x":null},{}]"#.encode_utf16().collect();
        let mut out=[0;42];
        assert_eq!(projected(&s,&mut out),Some(42));
        assert_eq!(out[0],(1<<1)|(1<<9));assert_eq!(out[21],0);
        assert_eq!(String::from_utf16(&s[out[3] as usize..out[4] as usize]).unwrap(),r#""Café""#);
        assert_eq!(out[19],128);assert_eq!(out[20],0);
        for input in [r#"[{"name":"a","name":"b"}]"#, r#"[{"\u006eame":"a"}]"#, r#"[{"x":{}}]"#] {
            assert!(projected(&input.encode_utf16().collect::<Vec<_>>(),&mut out).is_none());
        }
    }
    #[test]fn projection_escape_mask_from_single_pass(){
        let input=r#"[{"name":"Café🧪","url":"https:\/\/example.test","tags":"a\\b","state":"\u0041","ignored":"\n"}]"#;
        let units:Vec<_>=input.encode_utf16().collect();
        let mut out=[0;PROJECTION_STRIDE];
        assert_eq!(projected(&units,&mut out),Some(PROJECTION_STRIDE));
        assert_eq!(out[0],(1<<1)|(1<<2)|(1<<5)|(1<<7)|(1<<12)|(1<<15)|(1<<17));
        for field in [1,2,5,7]{
            let at=1+field*2;
            assert_eq!(units[out[at] as usize],34);
            assert_eq!(units[out[at+1] as usize-1],34);
        }
        for bad in [r#"[{"name":"\u00zz"}]"#,r#"[{"name":"\q"}]"#,r#"[{"\u006eame":"a"}]"#]{
            assert!(projected(&bad.encode_utf16().collect::<Vec<_>>(),&mut out).is_none());
        }
    }
    #[test]fn projection_integer_and_string_types(){
        let mut out=[0;21];
        for (input,value) in [(r#"[{"bitrate":-2147483648}]"#,i32::MIN),(r#"[{"bitrate":2147483647}]"#,i32::MAX)] {
            assert_eq!(projected(&input.encode_utf16().collect::<Vec<_>>(),&mut out),Some(21));
            assert_eq!(out[19],value);
        }
        for input in [r#"[{"bitrate":2147483648}]"#,r#"[{"bitrate":"128"}]"#,r#"[{"bitrate":1.5}]"#,r#"[{"name":null}]"#,r#"[{"name":true}]"#] {
            assert!(projected(&input.encode_utf16().collect::<Vec<_>>(),&mut out).is_none());
        }
    }
    #[test]fn malformed_or_noncanonical_falls_back(){
        for s in ["", "[1]", "[{},]", "[{a:1}]", "[{\"a\":01}]", "[{\"a\":1.}]", "[{\"a\":1e}]", "[{\"a\":truex}]", "[{}] extra", "[{\"a\":1e999}]", "[{\"a\":\"\\q\"}]", "[{\"a\":{\"b\":}}]"]{assert!(run(s).is_none(),"{s}");}
        assert!(run(&format!("[{{\"a\":{}0{}}}]", "[".repeat(70), "]".repeat(70))).is_none());
        assert!(run(&format!("[{}{{}}]", "{},".repeat(MAX_RECORDS))).is_none());
    }
}
