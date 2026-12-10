import {useEffect,useState} from 'react'
import {Link,useNavigate,useParams,useSearchParams} from 'react-router-dom'
import {ZoomIn,ZoomOut,Maximize2,ChevronLeft,ChevronRight,Check,X,Download} from 'lucide-react'
import {BarChart,Bar,XAxis,YAxis,Tooltip,ResponsiveContainer,CartesianGrid} from 'recharts'
import {PageHeader,DataTable,StatusBadge,SearchInput,Modal,Field,DemoBanner,StatCard,useToast,EmptyState,LoadingState} from '../../components/common/ui'

import {download,toCSV} from '../../utils/download'
import {apiRequest,apiBlob} from '../../api'
import {Award,Users,TrendingUp,TrendingDown} from 'lucide-react'
export function Results(){
  const [sp]=useSearchParams()
  const nav=useNavigate()
  const toast=useToast()
  const [q,setQ]=useState(sp.get('q')||'')
  const [d,setD]=useState('')
  const [s,setS]=useState('')
  const [st,setSt]=useState('')
  const [rows,setRows]=useState([])
  const [loading,setLoading]=useState(true)
  const [error,setError]=useState('')
  const [publishing,setPublishing]=useState(null)

  const value=(r,camel,snake)=>r?.[camel]??r?.[snake]
  const loadRows=async()=>{
    setLoading(true)
    setError('')
    try{
      const data=await apiRequest('/api/v1/results')
      const list=Array.isArray(data)?data:Array.isArray(data?.content)?data.content:[]
      setRows(list.map(r=>({
        submissionId:value(r,'submissionId','submission_id'),
        resultId:value(r,'resultId','result_id'),
        examTitle:value(r,'examTitle','exam_title')||'Exam',
        enrollment:value(r,'enrollmentNo','enrollment_no')||'—',
        student:value(r,'studentName','student_name')||'—',
        department:r.department||'—',
        subject:r.subject||'—',
        marks:value(r,'marks','marks'),
        maxMarks:value(r,'maxMarks','max_marks'),
        percentage:r.percentage,
        status:r.status||'pending',
        publishedAt:value(r,'publishedAt','published_at')
      })))
    }catch(err){
      setError(err.message||'Unable to load results.')
    }finally{
      setLoading(false)
    }
  }

  useEffect(()=>{loadRows()},[])

  const departments=[...new Set(rows.map(r=>r.department).filter(x=>x&&x!=='—'))].sort()
  const subjects=[...new Set(rows.map(r=>r.subject).filter(x=>x&&x!=='—'))].sort()
  const statuses=[...new Set(rows.map(r=>r.status).filter(Boolean))].sort()
  const filtered=rows.filter(r=>
    (!q||`${r.enrollment} ${r.student} ${r.examTitle}`.toLowerCase().includes(q.toLowerCase()))&&
    (!d||r.department===d)&&(!s||r.subject===s)&&(!st||r.status===st)
  )

  async function publishResult(row){
    if(!row.submissionId)return
    setPublishing(row.submissionId)
    try{
      await apiRequest(`/api/v1/results/submissions/${row.submissionId}/publish`,{method:'POST'})
      toast('Result published successfully.')
      await loadRows()
    }catch(err){
      toast(err.message||'Result could not be published. Check that all questions are reviewed.','error')
    }finally{
      setPublishing(null)
    }
  }

  return <>
    <PageHeader title="Evaluation Results" sub="Live examination results from the database"/>
    <div className="card">
      <div className="filters">
        <SearchInput value={q} onChange={setQ} placeholder="Search student, enrollment or exam"/>
        <select aria-label="Department" value={d} onChange={e=>setD(e.target.value)}>
          <option value="">All departments</option>
          {departments.map(x=><option key={x} value={x}>{x}</option>)}
        </select>
        <select aria-label="Subject" value={s} onChange={e=>setS(e.target.value)}>
          <option value="">All subjects</option>
          {subjects.map(x=><option key={x} value={x}>{x}</option>)}
        </select>
        <select aria-label="Status" value={st} onChange={e=>setSt(e.target.value)}>
          <option value="">All statuses</option>
          {statuses.map(x=><option key={x} value={x}>{x.replaceAll('_',' ')}</option>)}
        </select>
        <button className="btn ghost sm" onClick={loadRows}>Refresh</button>
      </div>
      {loading?<LoadingState text="Loading database results..."/>:
        error?<div><p className="err">{error}</p><button className="btn primary" onClick={loadRows}>Retry</button></div>:
        <DataTable pageSize={8} rows={filtered} columns={[
          {key:'enrollment',label:'Enrollment'},
          {key:'student',label:'Student'},
          {key:'examTitle',label:'Exam'},
          {key:'department',label:'Department'},
          {key:'subject',label:'Subject'},
          {key:'marks',label:'Marks',render:r=>r.marks==null?'—':Number(r.marks).toFixed(2)},
          {key:'maxMarks',label:'Max marks',render:r=>Number(r.maxMarks).toFixed(2)},
          {key:'percentage',label:'Percentage',render:r=>r.percentage==null?'—':`${Number(r.percentage).toFixed(2)}%`},
          {key:'status',label:'Status',render:r=><StatusBadge status={r.status}/>},
          {key:'actions',label:'Actions',sortable:false,render:r=><div className="row" style={{gap:6}}>
            <button className="btn ghost sm" onClick={()=>nav(`/results/${r.submissionId}`)}>View</button>
            {r.resultId==null&&<button className="btn primary sm" disabled={publishing===r.submissionId} onClick={()=>publishResult(r)}>
              {publishing===r.submissionId?'Publishing...':'Publish'}
            </button>}
          </div>}
        ]}/>
      }
    </div>
  </>
}

export function Analytics(){
  const toast=useToast()
  const [d,setD]=useState('')
  const [rows,setRows]=useState([])
  const [loading,setLoading]=useState(true)
  const [error,setError]=useState('')

  async function loadRows(){
    setLoading(true)
    setError('')
    try{
      const data=await apiRequest('/api/v1/results')
      const list=Array.isArray(data)?data:Array.isArray(data?.content)?data.content:[]
      setRows(list.map(r=>({
        enrollment:r.enrollmentNo??r.enrollment_no??'',
        student:r.studentName??r.student_name??'',
        exam:r.examTitle??r.exam_title??'',
        department:r.department||'—',
        subject:r.subject||'—',
        marks:r.marks,
        maxMarks:r.maxMarks??r.max_marks,
        percentage:r.percentage,
        status:r.status||'pending'
      })))
    }catch(err){
      setError(err.message||'Unable to load analytics.')
    }finally{
      setLoading(false)
    }
  }

  useEffect(()=>{loadRows()},[])

  const departments=[...new Set(rows.map(r=>r.department).filter(x=>x&&x!=='—'))].sort()
  const filtered=rows.filter(r=>!d||r.department===d)
  const published=filtered.filter(r=>r.marks!=null&&r.maxMarks!=null&&Number(r.maxMarks)>0)
  const percentageOf=r=>r.percentage!=null?Number(r.percentage):(Number(r.marks)/Number(r.maxMarks))*100
  const percentages=published.map(percentageOf).filter(Number.isFinite)
  const average=percentages.length?(percentages.reduce((a,b)=>a+b,0)/percentages.length).toFixed(2):'—'
  const highest=percentages.length?Math.max(...percentages).toFixed(2):'—'
  const lowest=percentages.length?Math.min(...percentages).toFixed(2):'—'
  const completion=filtered.length?Math.round((published.length/filtered.length)*100):0

  const distribution=[
    {range:'0–39%',count:percentages.filter(x=>x<40).length},
    {range:'40–59%',count:percentages.filter(x=>x>=40&&x<60).length},
    {range:'60–79%',count:percentages.filter(x=>x>=60&&x<80).length},
    {range:'80–100%',count:percentages.filter(x=>x>=80&&x<=100).length}
  ]

  const groupedAverage=(key)=>{
    const groups={}
    published.forEach(r=>{
      const name=r[key]||'Unknown'
      if(!groups[name])groups[name]=[]
      const p=percentageOf(r)
      if(Number.isFinite(p))groups[name].push(p)
    })
    return Object.entries(groups).map(([name,values])=>({
      name:name.length>18?name.slice(0,18)+'…':name,
      average:Number((values.reduce((a,b)=>a+b,0)/values.length).toFixed(2))
    }))
  }

  const departmentData=groupedAverage('department')
  const subjectData=groupedAverage('subject')

  function downloadReport(){
    const report=filtered.map(r=>({
      enrollment:r.enrollment,
      student:r.student,
      exam:r.exam,
      department:r.department,
      subject:r.subject,
      marks:r.marks??'',
      max_marks:r.maxMarks??'',
      percentage:r.percentage??(r.marks!=null&&Number(r.maxMarks)>0?percentageOf(r).toFixed(2):''),
      status:r.status
    }))
    if(!report.length){toast('No records available to export.','error');return}
    download('promote-results-report.csv',toCSV(report),'text/csv')
    toast('Results report downloaded.')
  }

  return <>
    <PageHeader title="Analytics & Reports" sub="Live statistics calculated from published results">
      <button className="btn primary" onClick={downloadReport}><Download size={16}/>Download CSV</button>
    </PageHeader>
    <div className="filters">
      <select aria-label="Department" value={d} onChange={e=>setD(e.target.value)}>
        <option value="">All departments</option>
        {departments.map(x=><option key={x} value={x}>{x}</option>)}
      </select>
      <button className="btn ghost sm" onClick={loadRows}>Refresh</button>
    </div>
    {loading?<LoadingState text="Loading analytics..."/>:
      error?<div className="card"><p className="err">{error}</p><button className="btn primary" onClick={loadRows}>Retry</button></div>:
      <>
        <div className="grid g4">
          <StatCard icon={Users} label="Published results" value={published.length} color="blue"/>
          <StatCard icon={Award} label="Average percentage" value={average==='—'?'—':`${average}%`}/>
          <StatCard icon={TrendingUp} label="Highest percentage" value={highest==='—'?'—':`${highest}%`} color="orange"/>
          <StatCard icon={TrendingDown} label="Lowest percentage" value={lowest==='—'?'—':`${lowest}%`} color="purple"/>
        </div>
        <div className="grid g2" style={{marginTop:16}}>
          <div className="card">
            <h3>Percentage distribution</h3>
            <div style={{height:230}}>
              <ResponsiveContainer><BarChart data={distribution}>
                <CartesianGrid strokeDasharray="3 3" vertical={false}/>
                <XAxis dataKey="range" fontSize={11}/>
                <YAxis allowDecimals={false} fontSize={11}/>
                <Tooltip/>
                <Bar dataKey="count" fill="#2563eb" radius={[4,4,0,0]}/>
              </BarChart></ResponsiveContainer>
            </div>
          </div>
          <div className="card">
            <h3>Average percentage by department</h3>
            <div style={{height:230}}>
              <ResponsiveContainer><BarChart data={departmentData}>
                <XAxis dataKey="name" fontSize={11}/>
                <YAxis domain={[0,100]} fontSize={11}/>
                <Tooltip/>
                <Bar dataKey="average" fill="#14b8a6" radius={[4,4,0,0]}/>
              </BarChart></ResponsiveContainer>
            </div>
          </div>
          <div className="card">
            <h3>Average percentage by subject</h3>
            <div style={{height:230}}>
              <ResponsiveContainer><BarChart data={subjectData}>
                <XAxis dataKey="name" fontSize={11}/>
                <YAxis domain={[0,100]} fontSize={11}/>
                <Tooltip/>
                <Bar dataKey="average" fill="#22a447" radius={[4,4,0,0]}/>
              </BarChart></ResponsiveContainer>
            </div>
          </div>
          <div className="card">
            <h3>Result publishing completion</h3>
            <div className="bar"><i style={{width:`${completion}%`}}/></div>
            <p className="muted">{published.length} of {filtered.length} submissions published ({completion}%)</p>
          </div>
        </div>
      </>
    }
  </>
}const FB=[['Correct definition','Correct use of extends','Example is relevant'],['Types of inheritance missing','Advantages not explained']]
export function AnswerViewer(){
  const {id}=useParams()
  const [detail,setDetail]=useState(null)
  const [pdfUrl,setPdfUrl]=useState('')
  const [fileType,setFileType]=useState('pdf')
  const [zoom,setZoom]=useState(1)
  const [pg,setPg]=useState(1)
  const [qi,setQi]=useState(0)
  const [loading,setLoading]=useState(true)
  const [error,setError]=useState('')

  useEffect(()=>{
    let cancelled=false
    let objectUrl=''

    async function load(){
      setLoading(true)
      setError('')
      setDetail(null)
      setPdfUrl('')
      setFileType('pdf')
      setQi(0)
      setPg(1)

      try{
        const data=await apiRequest(`/api/v1/reviews/submissions/${id}`)
        if(!data||!Array.isArray(data.questions)){
          throw new Error('Unexpected submission detail response')
        }

        const blob=await apiBlob(`/api/v1/exams/${data.examId}/submissions/${id}/file`)
        const mime=String(blob.type||'').toLowerCase()
        const isImage=mime.startsWith('image/') || /\.(png|jpe?g|webp)$/i.test(data.originalName||'')
        const isPdf=mime.includes('pdf') || /\.pdf$/i.test(data.originalName||'')

        if(!isImage&&!isPdf&&!mime.includes('octet-stream')){
          throw new Error('Uploaded document format supported nahi hai.')
        }


        objectUrl=URL.createObjectURL(blob)

        if(!cancelled){
          setFileType(isImage?'image':'pdf')
          setDetail(data)
          setPdfUrl(objectUrl)
          setLoading(false)
        }
      }catch(err){
        if(!cancelled){
          setError(err.message||'Could not load answer sheet')
          setLoading(false)
        }
      }
    }

    load()

    return ()=>{
      cancelled=true
      if(objectUrl) URL.revokeObjectURL(objectUrl)
    }
  },[id])

  if(loading) return <><PageHeader title="Detailed Answer Sheet" sub="Loading submission and PDF..."/><LoadingState text="Loading real answer sheet and AI evaluation..."/></>
  if(error) return <><PageHeader title="Detailed Answer Sheet" sub={`Submission ${id}`}/><div className="card"><p className="no">{error}</p></div></>
  if(!detail) return <><PageHeader title="Detailed Answer Sheet"/><EmptyState title="Submission details not available"/></>

  const questions=detail.questions||[]
  const q=questions[qi]
  const pageCount=Number(detail.pageCount)||0
  const answers=Array.isArray(q?.studentAnswers)?q.studentAnswers:[]
  const strengths=Array.isArray(q?.strengths)?q.strengths:[]
  const improvements=Array.isArray(q?.improvements)?q.improvements:[]
  const concepts=Array.isArray(q?.expectedConcepts)?q.expectedConcepts:[]
  const confidence=q?.confidence==null?null:Math.round(Number(q.confidence)*100)
  const marks=q?.finalMarks??q?.marks??q?.suggestedMarks??0

  return <>
    <PageHeader
      title={`${detail.studentName||'Student'} — Detailed Answer Sheet`}
      sub={`${detail.enrollmentNo||'—'} · ${detail.examTitle||'Exam'} · ${detail.originalName||''}`}
    />

    <div className="viewer">
      <div className="card">
        <div className="row" style={{marginBottom:10}}>
          <button className="btn ghost sm" aria-label="Previous page" disabled={pg<=1} onClick={()=>setPg(p=>p-1)}><ChevronLeft size={14}/></button>
          <span>Page {pg} / {pageCount||'—'}</span>
          <button className="btn ghost sm" aria-label="Next page" disabled={!pageCount||pg>=pageCount} onClick={()=>setPg(p=>p+1)}><ChevronRight size={14}/></button>
          <span style={{flex:1}}/>
          <button className="btn ghost sm" aria-label="Zoom out" onClick={()=>setZoom(z=>Math.max(.5,z-.15))}><ZoomOut size={14}/></button>
          <button className="btn ghost sm" aria-label="Zoom in" onClick={()=>setZoom(z=>Math.min(1.8,z+.15))}><ZoomIn size={14}/></button>
          <button className="btn ghost sm" onClick={()=>setZoom(1)}><Maximize2 size={14}/>Fit</button>
        </div>

        <div className="paper-wrap" style={{padding:0,background:'#cbd5e1'}}>
          {pdfUrl&&(fileType==='image'?(
            <img
              src={pdfUrl}
              alt="Uploaded answer sheet"
              style={{width:'100%',height:'520px',objectFit:'contain',transform:`scale(${zoom})`,transformOrigin:'center center'}}
            />
          ):(
            <iframe
              title="Uploaded answer sheet PDF"
              src={`${pdfUrl}#page=${pg}&zoom=${Math.round(zoom*100)}`}
              style={{width:'100%',height:'520px',border:0,display:'block',background:'#fff'}}
            />
          ))}
        </div>
        <p className="muted" style={{fontSize:12,marginTop:8}}>
          Original uploaded document: {detail.originalName||'Answer sheet'}
        </p>
      </div>

      <div className="card">
        {q?<>
          <div className="row">
            <button className="btn ghost sm" disabled={qi===0} onClick={()=>setQi(i=>i-1)}>Prev Q</button>
            <b style={{flex:1}}>Q{q.questionNumber??qi+1}: {q.questionText||'Question'}</b>
            <button className="btn ghost sm" disabled={qi>=questions.length-1} onClick={()=>setQi(i=>i+1)}>Next Q</button>
          </div>

          <h3 style={{marginTop:14}}>
            Marks: <span className="ok">{marks} / {q.maxMarks??'—'}</span>
          </h3>

          <p><b>Evaluation status:</b> {q.status||'Not available'}</p>

          <h4>Student answer</h4>
          {answers.length?answers.map((a,i)=><div key={i} style={{marginBottom:12}}>
            <p><b>{a.subpart||`Answer ${i+1}`}</b></p>
            <p style={{whiteSpace:'pre-wrap'}}>{a.student_answer||'No answer text extracted.'}</p>
            {a.feedback&&<p><b>Feedback:</b> {a.feedback}</p>}
            {Array.isArray(a.strengths)&&a.strengths.length>0&&<p><b>Strengths:</b> {a.strengths.join(', ')}</p>}
            {Array.isArray(a.improvements)&&a.improvements.length>0&&<p><b>Improvements:</b> {a.improvements.join(', ')}</p>}
          </div>):<p className="muted">No extracted student answer is available for this question.</p>}

          {q.expectedAnswer&&<><h4>Expected answer</h4><p style={{whiteSpace:'pre-wrap'}}>{q.expectedAnswer}</p></>}

          {q.feedback&&<><h4>AI feedback</h4><p style={{whiteSpace:'pre-wrap'}}>{q.feedback}</p></>}

          {strengths.length>0&&<>
            <b>Correct concepts / strengths</b>
            <ul className="list">{strengths.map((t,i)=><li key={i} className="ok">✔ {t}</li>)}</ul>
          </>}

          {improvements.length>0&&<>
            <b>Missing concepts / improvements</b>
            <ul className="list">{improvements.map((t,i)=><li key={i} className="no">✘ {t}</li>)}</ul>
          </>}

          {concepts.length>0&&<p><b>Expected concepts:</b> {concepts.join(', ')}</p>}

          {q.answerVariants?.length>0&&<p><b>Accepted variants:</b> {q.answerVariants.join('; ')}</p>}

          {confidence!==null&&Number.isFinite(confidence)&&<>
            <b>AI confidence: {confidence}%</b>
            <div className="bar"><i style={{width:`${Math.max(0,Math.min(100,confidence))}%`}}/></div>
          </>}

          {q.reviewRequired&&<p className="no"><b>Faculty review required</b>{q.reviewReasons?.length?`: ${q.reviewReasons.join(', ')}`:''}</p>}

          {q.reviewDecision&&<p><b>Faculty decision:</b> {q.reviewDecision}</p>}
          {q.reviewComment&&<p><b>Faculty comment:</b> {q.reviewComment}</p>}
          {q.finalMarks!=null&&<p><b>Final faculty marks:</b> {q.finalMarks} / {q.maxMarks}</p>}
        </>:<EmptyState title="No question evaluations available"/>}

        <p className="muted" style={{marginTop:14,fontSize:12}}>
          Question {questions.length?qi+1:0} of {questions.length}
        </p>
      </div>
    </div>
  </>
}
export function ReviewQueue(){
  const toast=useToast()
  const [items,setItems]=useState([])
  const [m,setM]=useState(null)
  const [v,setV]=useState('')
  const [loading,setLoading]=useState(true)
  const [error,setError]=useState('')
  const [busyId,setBusyId]=useState(null)

  async function loadQueue(){
    setLoading(true)
    setError('')
    try{
      const data=await apiRequest('/api/v1/reviews/queue')
      if(!Array.isArray(data)) throw new Error('Unexpected review queue response')
      setItems(data.map(x=>{
  const evaluationId=x.evaluationId??x.evaluation_id
  const submissionId=x.submissionId??x.submission_id
  const enrollmentNo=x.enrollmentNo??x.enrollment_no
  const studentName=x.studentName??x.student_name
  const questionNumber=x.questionNumber??x.question_number
  const suggestedMarks=x.suggestedMarks??x.suggested_marks
  const maxMarks=x.maxMarks??x.max_marks
  const confidence=x.confidence

  return {
    ...x,
    evaluationId,
    submissionId,
    enrollmentNo,
    studentName,
    questionNumber,
    id:evaluationId,
    name:studentName,
    q:questionNumber,
    ai:Number(suggestedMarks),
    max:Number(maxMarks),
    conf:confidence==null?null:Math.round(Number(confidence)*100)
  }
}))
    }catch(err){
      setError(err.message||'Could not load review queue')
    }finally{
      setLoading(false)
    }
  }

  useEffect(()=>{
    loadQueue()
  },[])

  async function submitReview(r,decision,marks){
    const finalMarks=Number(marks)

    if(marks===null||String(marks).trim()===''||!Number.isFinite(finalMarks)||finalMarks<0||finalMarks>r.max){
      toast(`Enter marks between 0 and ${r.max}`,'error')
      return
    }

    setBusyId(r.evaluationId)

    try{
      await apiRequest(`/api/v1/reviews/evaluations/${r.evaluationId}`,{
        method:'POST',
        body:JSON.stringify({
          decision,
          final_marks:finalMarks,
          comment:null,
          reason:null
        })
      })

      setItems(current=>current.filter(x=>x.evaluationId!==r.evaluationId))
      setM(null)
      toast(decision==='approve'?'Evaluation approved successfully':'Marks updated successfully')
    }catch(err){
      toast(err.message||'Could not save faculty review','error')
    }finally{
      setBusyId(null)
    }
  }

  return <>
    <PageHeader title="Faculty Review Queue" sub="AI evaluations awaiting faculty review"/>
    <div className="card">
      {loading?<LoadingState text="Loading review queue..."/>:
      error?<EmptyState title="Could not load review queue">
        <p className="muted">{error}</p>
        <button className="btn primary sm" onClick={loadQueue}>Retry</button>
      </EmptyState>:
      items.length===0?<EmptyState title="Queue is empty — nice work!"/>:
      <DataTable rows={items} columns={[
        {key:'id',label:'Enrollment',render:r=>r.enrollmentNo},
        {key:'name',label:'Student'},
        {key:'q',label:'Question'},
        {key:'ai',label:'Suggested marks',render:r=>`${r.ai} / ${r.max}`},
        {key:'conf',label:'Confidence',render:r=>r.conf==null?'—':`${r.conf}%`},
        {key:'a',label:'',sortable:false,render:r=><span className="row">
          <button className="btn primary sm" disabled={busyId!==null} onClick={()=>submitReview(r,'approve',r.ai)}>
            <Check size={14}/>{busyId===r.evaluationId?'Saving...':'Approve'}
          </button>
          <button className="btn ghost sm" disabled={busyId!==null} onClick={()=>{setM(r);setV(String(r.ai))}}>Adjust</button>
          <Link className="link" to={`/results/${r.submissionId}`}>Open</Link>
        </span>}
      ]}/>}
    </div>

    {m&&<Modal title={`Adjust marks — ${m.name}`} onClose={()=>busyId===null&&setM(null)} footer={<>
      <button className="btn ghost" disabled={busyId!==null} onClick={()=>setM(null)}>Cancel</button>
      <button className="btn primary" disabled={busyId!==null} onClick={()=>submitReview(m,'adjust',v)}>
        {busyId===m.evaluationId?'Saving...':'Save'}
      </button>
    </>}>
      <Field label={`Marks (max ${m.max})`}>
        <input type="number" min="0" max={m.max} step="0.5" value={v} onChange={e=>setV(e.target.value)}/>
      </Field>
    </Modal>}
  </>
}