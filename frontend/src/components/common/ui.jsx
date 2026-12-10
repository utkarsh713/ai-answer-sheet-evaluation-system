import {createContext,useContext,useState,useCallback,useRef} from 'react'
import {X,Search,UploadCloud,FileText,Trash2,Inbox,Loader2,ChevronUp,ChevronDown,CheckCircle2,AlertCircle,Info} from 'lucide-react'
const TC=createContext()
export const useToast=()=>useContext(TC)
export function ToastProvider({children}){
  const [list,setList]=useState([])
  const toast=useCallback((msg,type='success')=>{const id=Math.random();setList(l=>[...l,{id,msg,type}]);setTimeout(()=>setList(l=>l.filter(t=>t.id!==id)),3500)},[])
  return <TC.Provider value={toast}>{children}<div className="toasts" role="status" aria-live="polite">{list.map(t=><div key={t.id} className={`toast ${t.type}`}>{t.type==='error'?<AlertCircle size={16}/>:t.type==='info'?<Info size={16}/>:<CheckCircle2 size={16}/>}{t.msg}</div>)}</div></TC.Provider>
}
export const DemoBanner=({children})=><div className="demo-banner"><Info size={16}/>{children||'Frontend demo — sample data only. No backend, OCR or AI is connected.'}</div>
export const PageHeader=({title,sub,children})=><div className="page-header"><div><h1>{title}</h1>{sub&&<p>{sub}</p>}</div><div className="actions">{children}</div></div>
export const StatCard=({icon:I,label,value,color='green'})=><div className="card stat"><span className={`ico ${color}`}><I size={20}/></span><div><b>{value}</b><small>{label}</small></div></div>
const tone={Completed:'green',Evaluated:'green',Approved:'green',Scheduled:'blue',Draft:'gray',Processing:'blue','In Evaluation':'blue',Pending:'orange',Queued:'gray',Failed:'red',Uploaded:'green',Uploading:'blue',Ready:'gray'}
export const StatusBadge=({status})=><span className={`badge ${tone[status]||'gray'}`}>{status}</span>
export const SearchInput=({value,onChange,placeholder='Search…'})=><label className="search"><Search size={16}/><input aria-label={placeholder} value={value} onChange={e=>onChange(e.target.value)} placeholder={placeholder}/></label>
export const EmptyState=({title='Nothing here yet',children})=><div className="empty"><Inbox size={36}/><p>{title}</p>{children}</div>
export const LoadingState=({text='Loading…'})=><div className="empty"><Loader2 size={32} className="spin"/><p>{text}</p></div>
export function Modal({title,onClose,children,footer}){return <div className="overlay" onClick={onClose}><div className="modal" role="dialog" aria-modal="true" aria-label={title} onClick={e=>e.stopPropagation()}><div className="modal-h"><h3>{title}</h3><button className="icon-btn" aria-label="Close" onClick={onClose}><X size={18}/></button></div><div className="modal-b">{children}</div>{footer&&<div className="modal-f">{footer}</div>}</div></div>}
export const ConfirmDialog=({title='Are you sure?',message,onConfirm,onCancel,confirmText='Confirm'})=><Modal title={title} onClose={onCancel} footer={<><button className="btn ghost" onClick={onCancel}>Cancel</button><button className="btn danger" onClick={onConfirm}>{confirmText}</button></>}><p>{message}</p></Modal>
export const Field=({label,error,children})=><label className="field"><span>{label}</span>{children}{error&&<em className="err">{error}</em>}</label>
export function DataTable({columns,rows,pageSize=8,empty='No records match your filters'}){
  const [sort,setSort]=useState(null);const [page,setPage]=useState(0)
  if(!rows.length)return <EmptyState title={empty}/>
  const data=[...rows];if(sort)data.sort((a,b)=>{const x=a[sort.key],y=b[sort.key];const r=typeof x==='number'?x-y:String(x).localeCompare(String(y));return sort.dir==='asc'?r:-r})
  const pages=Math.ceil(data.length/pageSize),cur=Math.min(page,pages-1)
  const tog=k=>setSort(s=>s&&s.key===k?{key:k,dir:s.dir==='asc'?'desc':'asc'}:{key:k,dir:'asc'})
  return <div><div className="table-wrap"><table><thead><tr>{columns.map(c=><th key={c.key}>{c.sortable===false?c.label:<button className="th-btn" onClick={()=>tog(c.key)}>{c.label}{sort?.key===c.key&&(sort.dir==='asc'?<ChevronUp size={12}/>:<ChevronDown size={12}/>)}</button>}</th>)}</tr></thead>
  <tbody>{data.slice(cur*pageSize,(cur+1)*pageSize).map((r,i)=><tr key={r.id??i}>{columns.map(c=><td key={c.key}>{c.render?c.render(r):r[c.key]}</td>)}</tr>)}</tbody></table></div>
  {pages>1&&<div className="pager"><button className="btn ghost sm" disabled={cur===0} onClick={()=>setPage(cur-1)}>Prev</button><span>Page {cur+1} / {pages}</span><button className="btn ghost sm" disabled={cur>=pages-1} onClick={()=>setPage(cur+1)}>Next</button></div>}</div>
}
const okType=(f,accept)=>accept.some(a=>f.type===a||f.name.toLowerCase().endsWith(a.replace('image/','.').replace('application/','.')))
export function FileUpload({multiple=false,accept=['application/pdf','image/png','image/jpeg'],maxMB=10,onFiles,label}){
  const ref=useRef();const [drag,setDrag]=useState(false);const toast=useToast()
  const take=list=>{const ok=[];[...list].forEach(f=>{if(!okType(f,accept))toast(`${f.name}: only PDF/PNG/JPG allowed`,'error');else if(f.size>maxMB*1048576)toast(`${f.name}: exceeds ${maxMB} MB`,'error');else ok.push(f)});if(ok.length)onFiles(multiple?ok:ok.slice(0,1))}
  return <div className={`drop ${drag?'on':''}`} role="button" tabIndex={0} onKeyDown={e=>(e.key==='Enter'||e.key===' ')&&ref.current.click()} onClick={()=>ref.current.click()} onDragOver={e=>{e.preventDefault();setDrag(true)}} onDragLeave={()=>setDrag(false)} onDrop={e=>{e.preventDefault();setDrag(false);take(e.dataTransfer.files)}}>
    <UploadCloud size={36}/><p>{label||`Drag & drop ${multiple?'files':'a file'} here`}</p><small>or click to browse · PDF/PNG/JPG · max {maxMB} MB (stays in your browser)</small>
    <input ref={ref} type="file" hidden multiple={multiple} accept=".pdf,.png,.jpg,.jpeg" onChange={e=>{take(e.target.files);e.target.value=''}}/></div>
}
export const fmtSize=b=>b>1048576?(b/1048576).toFixed(1)+' MB':Math.max(1,Math.round(b/1024))+' KB'
export const FileRow=({file,onRemove,extra})=><div className="filerow"><FileText size={20}/><div><b>{file.name}</b><small>{fmtSize(file.size)} · {file.type||'file'}</small></div>{extra}<button className="icon-btn" aria-label={`Remove ${file.name}`} onClick={onRemove}><Trash2 size={16}/></button></div>
