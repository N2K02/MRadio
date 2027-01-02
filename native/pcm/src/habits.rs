//! Numeric, locally learned station preference model. No station IDs,
//! network handles, listening content, persistence, dates or retained state.
const SLOTS:usize=48;
const MAX:usize=41; // 40 retained, one incoming
const MIN_MINUTES:f64=15.0;
const MIN_CONFIDENCE:f64=0.5;
fn valid(rows:&[f64],count:usize)->bool{
    count<=MAX&&rows.len()==count*SLOTS&&rows.iter().all(|v|v.is_finite()&&*v>=0.0)
}
fn predict(rows:&[f64],eligible:&[i32],hour:usize,weekend:bool)->Option<(i32,f64)>{
    if hour>=24||!valid(rows,eligible.len())||eligible.iter().any(|&x|x!=0&&x!=1){return None;}
    let own=if weekend{24}else{0};let other=24-own;
    // Every station uses the same three civil-hour indices in the same order.
    let hours=[((hour+23)%24,0.5),(hour,1.0),((hour+1)%24,0.5)];
    let mut best=-1;
    let mut best_score=0.0f64;
    let mut total=0.0f64;
    for (i,row) in rows.chunks_exact(SLOTS).enumerate(){
        if eligible[i]==0{continue;}
        let mut score=0.0f64;
        for (h,factor) in hours{
            score+=factor*(row[own+h]+0.25*row[other+h]);
        }
        if !score.is_finite(){return None;}
        if best<0||score>best_score{best=i as i32;best_score=score;}
        total+=score;
    }
    if !total.is_finite(){return None;}
    if best_score<MIN_MINUTES||total<=0.0{return Some((-1,0.0));}
    let confidence=best_score/total;
    if confidence>=MIN_CONFIDENCE{Some((best,confidence))}else{Some((-1,0.0))}
}
fn learn(rows:&mut[f64],n:usize,target:usize,slot:usize,minutes:f64,factor:f64,fade:bool,retained:&mut[i32;MAX])->Option<usize>{
    if !valid(rows,n)||target>=n||slot>=SLOTS||!minutes.is_finite()||minutes<=0.0||minutes>5.0
       ||!factor.is_finite()||!(0.0..=1.0).contains(&factor){return None;}
    let mut keep=[false;MAX];let mut sums=[0.0;MAX];
    for (i,row) in rows.chunks_exact_mut(SLOTS).enumerate(){
        let mut sum=0.0;
        for v in row.iter_mut(){if fade{*v*=factor;}sum+=*v;}
        if !sum.is_finite(){return None;}
        keep[i]=!fade||sum>=0.5;
        if !keep[i]&&i==target{row.fill(0.0);sum=0.0;}
        sums[i]=sum;
    }
    // Target removed by fading is reinserted at the end (LinkedHashMap parity).
    let target_was_kept=keep[target];
    keep[target]=true;
    rows[target*SLOTS+slot]+=minutes;
    if !rows[target*SLOTS+slot].is_finite(){return None;}
    let mut count=keep[..n].iter().filter(|&&x|x).count();
    while count>40{
        let mut weakest:Option<usize>=None;
        for i in 0..n{
            if i!=target&&keep[i]&&weakest.is_none_or(|old|sums[i]<sums[old]){weakest=Some(i);}
        }
        let i=weakest?;
        keep[i]=false;count-=1;
    }
    let mut used=0;
    for(i,&kept)in keep[..n].iter().enumerate(){
        if kept&&(i!=target||target_was_kept){
            retained[used]=i as i32;used+=1;
        }
    }
    if !target_was_kept{retained[used]=target as i32;used+=1;}
    Some(used)
}
/// # Safety
/// Aligned nonoverlapping rows (count*48), eligibility (count), output(2).
#[no_mangle]
pub unsafe extern "C" fn mradio_habit_predict(rows:*const f64,eligible:*const i32,count:usize,hour:usize,weekend:u8,out:*mut f64)->u8{
    if count>MAX||rows.is_null()||eligible.is_null()||out.is_null()||!rows.is_aligned()||!eligible.is_aligned()||!out.is_aligned(){return 0;}
    let rows=unsafe{core::slice::from_raw_parts(rows,count*SLOTS)};
    let eligible=unsafe{core::slice::from_raw_parts(eligible,count)};
    let Some((best,confidence))=predict(rows,eligible,hour,weekend!=0)else{return 0;};
    unsafe{*out=best as f64;*out.add(1)=confidence;}
    1
}
/// # Safety
/// Aligned nonoverlapping rows (count*48) and output (41). The caller uses
/// disposable scratch rows, committing them only on success.
#[no_mangle]
pub unsafe extern "C" fn mradio_habit_learn(rows:*mut f64,count:usize,target:usize,slot:usize,minutes:f64,factor:f64,fade:u8,out:*mut i32)->i32{
    if count>MAX||rows.is_null()||out.is_null()||!rows.is_aligned()||!out.is_aligned(){return -1;}
    let rows=unsafe{core::slice::from_raw_parts_mut(rows,count*SLOTS)};
    let mut retained=[0;MAX];
    let Some(used)=learn(rows,count,target,slot,minutes,factor,fade!=0,&mut retained)else{return -1;};
    unsafe{core::ptr::copy_nonoverlapping(retained.as_ptr(),out,used)};
    used as i32
}
#[cfg(test)]
mod tests{
    use super::*;
    fn reference_predict(rows:&[f64],eligible:&[i32],hour:usize,weekend:bool)->Option<(i32,f64)>{
    if hour>=24||!valid(rows,eligible.len())||eligible.iter().any(|&x|x!=0&&x!=1){return None;}
    let own=if weekend{24}else{0};let other=24-own;
    let mut best=-1;
    let mut best_score=0.0f64;
    let mut total=0.0f64;
    for (i,row) in rows.chunks_exact(SLOTS).enumerate(){
        if eligible[i]==0{continue;}
        let mut score=0.0f64;
        for (offset,factor) in [(23,0.5),(0,1.0),(1,0.5)]{
            let h=(hour+offset)%24;
            score+=factor*(row[own+h]+0.25*row[other+h]);
        }
        if !score.is_finite(){return None;}
        if best<0||score>best_score{best=i as i32;best_score=score;}
        total+=score;
    }
    if !total.is_finite(){return None;}
    if best_score<MIN_MINUTES||total<=0.0{return Some((-1,0.0));}
    let confidence=best_score/total;
    if confidence>=MIN_CONFIDENCE{Some((best,confidence))}else{Some((-1,0.0))}
}

    #[test]fn shared_hour_indices_preserve_prediction_bits(){
        let mut seed=23u64;
        for count in [0,1,2,5,40,41] {
            let rows:Vec<f64>=(0..count*SLOTS).map(|i|{
                seed=seed.wrapping_mul(6364136223846793005).wrapping_add(1);
                if i%7==0 {0.0}else{((seed>>32)%1000) as f64/13.0}
            }).collect();
            for mask in [0,1,2,3] {
                let eligible:Vec<i32>=(0..count).map(|i|if mask==3 {1}else if mask==0{0}else{(i%2==mask-1) as i32}).collect();
                for hour in 0..24 {
                    for weekend in [false,true] {
                        let actual=predict(&rows,&eligible,hour,weekend).map(|(i,v)|(i,v.to_bits()));
                        let expected=reference_predict(&rows,&eligible,hour,weekend).map(|(i,v)|(i,v.to_bits()));
                        assert_eq!(actual,expected);
                    }
                }
            }
        }
        let mut rows=[0.0;SLOTS*2];rows[SLOTS-1]=f64::NAN;
        assert_eq!(predict(&rows,&[0,1],23,false),None);
        assert_eq!(predict(&[0.0;SLOTS],&[2],0,false),None);
        assert_eq!(predict(&[0.0;SLOTS],&[1],24,false),None);
    }
    #[test]fn score_tie_weekend_and_invalid(){
        let mut rows=[0.0;SLOTS*2];rows[0]=25.0;rows[SLOTS]=25.0;
        assert_eq!(predict(&rows,&[1,1],0,false),Some((0,0.5)));
        assert_eq!(predict(&rows,&[0,1],0,false),Some((1,1.0)));
        assert_eq!(predict(&rows,&[1,1],0,true),Some((-1,0.0)));
        rows[0]=f64::NAN;assert_eq!(predict(&rows,&[1,0],0,false),None);
    }
    #[test]fn fade_prune_and_reinsert_target(){
        let mut rows=[0.0;SLOTS*3];
        rows[0]=0.1;rows[SLOTS]=5.0;rows[2*SLOTS]=2.0;
        let mut keep=[0;MAX];
        assert_eq!(learn(&mut rows,3,0,5,1.0,0.5,true,&mut keep),Some(3));
        assert_eq!(&keep[..3],&[1,2,0]);assert_eq!(rows[0],0.0);assert_eq!(rows[5],1.0);
        let mut full=[1.0;SLOTS*MAX];
        assert_eq!(learn(&mut full,MAX,40,0,1.0,1.0,false,&mut keep),Some(40));
        assert_eq!(keep[0],1);assert_eq!(keep[39],40);
        assert_eq!(learn(&mut full,MAX,MAX,0,1.0,1.0,false,&mut keep),None);
    }
}
