import {Routes,Route,Navigate} from 'react-router-dom'
import Layout from './components/layout/Layout'
import Login from './pages/Login'
import {Dashboard,Exams,CreateExam,EditExam,ExamDetails,UploadPaper,UploadSheets,Processing,Students,FacultyMgmt,Departments,UploadedRecords} from './pages/admin/Admin'
import {Results,Analytics,AnswerViewer,ReviewQueue} from './pages/faculty/Faculty'
import {MyResults,Profile,StudentExams} from './pages/student/Student'
import {Notifications,Settings,NotFound} from './pages/Misc'
import {useStore} from './data/store'
export default function App(){
  const {role}=useStore()
  return <Routes>
    <Route path="/login" element={<Login/>}/>
    <Route element={<Layout/>}>
      <Route path="/" element={<Navigate to="/dashboard" replace/>}/>
      <Route path="/dashboard" element={<Dashboard/>}/>
      <Route path="/exams" element={<Exams/>}/><Route path="/exams/new" element={<CreateExam/>}/><Route path="/exams/:id/edit" element={<EditExam/>}/><Route path="/exams/:id" element={<ExamDetails/>}/>
      <Route path="/uploaded-records" element={role === "admin" ? <UploadedRecords/> : <Navigate to="/dashboard" replace/>}/>
      <Route path="/question-papers" element={role === "admin" ? <UploadPaper/> : <Navigate to="/dashboard" replace/>}/><Route path="/answer-sheets" element={role === "admin" ? <UploadSheets/> : <Navigate to="/dashboard" replace/>}/>
      <Route path="/evaluation" element={<Processing/>}/>
      <Route path="/results" element={<Results/>}/><Route path="/results/:id" element={<AnswerViewer/>}/>
      <Route path="/analytics" element={<Analytics/>}/><Route path="/review" element={<ReviewQueue/>}/>
      <Route path="/students" element={<Students/>}/><Route path="/faculty" element={<FacultyMgmt/>}/><Route path="/departments" element={<Departments/>}/>
      <Route path="/student-exams" element={<StudentExams/>}/><Route path="/my-results" element={<MyResults/>}/><Route path="/profile" element={<Profile/>}/>
      <Route path="/notifications" element={<Notifications/>}/><Route path="/settings" element={<Settings/>}/>
      <Route path="*" element={<NotFound/>}/>
    </Route></Routes>
}
