// ALL DATA BELOW IS SAMPLE DATA FOR THE FRONTEND DEMO
export const DEPTS=['Computer Applications','Computer Science','Information Technology','Management']
export const PROGRAMS=['BCA','B.Tech CSE','BBA','MCA']
export const SUBJECTS=['Java Programming','Data Structures','Database Systems','Operating Systems','Web Technologies']
export const EXAMS=[
{id:'EX101',title:'End Semester Examination',session:'2024-25',dept:'Computer Applications',program:'BCA',semester:'4',subject:'Java Programming',date:'2025-04-25',max:100,duration:180,status:'Evaluated'},
{id:'EX102',title:'Mid Semester Examination',session:'2024-25',dept:'Computer Science',program:'B.Tech CSE',semester:'3',subject:'Data Structures',date:'2025-03-12',max:50,duration:90,status:'In Evaluation'},
{id:'EX103',title:'End Semester Examination',session:'2024-25',dept:'Information Technology',program:'MCA',semester:'2',subject:'Database Systems',date:'2025-05-02',max:100,duration:180,status:'Scheduled'}]
export const QUESTIONS=[
{id:1,no:'Q1',text:'Explain inheritance in Java.',answer:'Inheritance is a mechanism by which one class (child) acquires the properties and methods of another class (parent) using the extends keyword.',max:10,concepts:'definition, extends, reusability, types',partial:'2 marks per correct concept; 2 marks for example'},
{id:2,no:'Q2',text:'What is polymorphism?',answer:'Polymorphism is the ability of an object to take many forms: compile-time (overloading) and run-time (overriding).',max:10,concepts:'overloading, overriding, dynamic dispatch',partial:'3 marks each type; 4 marks for example'},
{id:3,no:'Q3',text:'Explain exception handling.',answer:'Exception handling uses try, catch, finally, throw and throws to handle run-time errors gracefully.',max:10,concepts:'try-catch, finally, throw/throws, checked vs unchecked',partial:'2.5 marks per concept'}]
const mk=(r,n,d,m,s,rv)=>({id:r,roll:r,name:n,dept:d,subject:'Java Programming',marks:m,max:100,status:s,review:rv})
export const RESULTS=[mk('BCA001','Aakash Sharma','Computer Applications',78,'Completed','Approved'),mk('BCA002','Neha Singh','Computer Applications',65,'Completed','Pending'),mk('BCA003','Rohan Verma','Computer Applications',82,'Completed','Approved'),mk('BCA004','Priya Gupta','Computer Applications',70,'Completed','Approved'),mk('BCA005','Karan Mehta','Computer Applications',60,'Completed','Pending'),mk('CSE011','Ishita Rao','Computer Science',88,'Completed','Approved'),mk('CSE012','Dev Malhotra','Computer Science',41,'Failed','Pending'),mk('IT021','Sana Khan','Information Technology',74,'Processing','Pending')]
export const QMARKS=[['Explain inheritance in Java.',8,10],['What is polymorphism?',7,10],['Explain exception handling.',9,10],['Write a program for multithreading.',8,10],['Explain collection framework.',8,10]]
export const STUDENTS=[{id:1,roll:'BCA001',name:'Aakash Sharma',email:'aakash@college.edu',dept:'Computer Applications',program:'BCA',semester:'4'},{id:2,roll:'BCA002',name:'Neha Singh',email:'neha@college.edu',dept:'Computer Applications',program:'BCA',semester:'4'},{id:3,roll:'BCA003',name:'Rohan Verma',email:'rohan.verma@college.edu',dept:'Computer Applications',program:'BCA',semester:'4'}]
export const FACULTY=[{id:1,name:'Dr. Meera Iyer',email:'meera@college.edu',dept:'Computer Applications',subject:'Java Programming'},{id:2,name:'Prof. Arjun Nair',email:'arjun@college.edu',dept:'Computer Science',subject:'Data Structures'}]
export const DEPT_ROWS=[{id:1,dept:'Computer Applications',subject:'Java Programming',code:'BCA401'},{id:2,dept:'Computer Science',subject:'Data Structures',code:'CS301'},{id:3,dept:'Information Technology',subject:'Database Systems',code:'IT202'}]
export const ACTIVITIES=['Java End Sem exam created · 2 hours ago','450 answer sheets uploaded · 3 hours ago','Evaluation completed (sample) · 5 hours ago','Results published · 1 day ago']
export const MARKS_DIST=[['0-10',4],['10-20',9],['20-30',22],['30-40',48],['40-50',75],['50-60',110],['60-70',92],['70-80',60],['80-90',24],['90-100',6]].map(([range,count])=>({range,count}))
export const GRADE_DIST=[{name:'A',value:36},{name:'B',value:40},{name:'C',value:20},{name:'D',value:4}]
export const STATUS_DIST=[{name:'Evaluated',value:320},{name:'Pending',value:130}]
export const DEPT_PERF=[{name:'Comp. Apps',avg:72.5},{name:'Comp. Sci',avg:68},{name:'IT',avg:70.2},{name:'Management',avg:64.8}]
export const SUBJ_AVG=SUBJECTS.map((s,i)=>({name:s.split(' ')[0],avg:[72.5,66,69,63,71][i]}))
export const JOBS=Array.from({length:12},(_,i)=>({id:`BCA${String(i+1).padStart(3,'0')}.pdf`,stage:i<5?'Completed':i<8?'Processing':i===8?'Failed':'Queued'}))
export const NOTIFS=[{id:1,text:'Results for Java Programming are ready (sample).',time:'2h ago',read:false},{id:2,text:'2 sheets are waiting in the faculty review queue.',time:'5h ago',read:false},{id:3,text:'Re-evaluation request received (sample).',time:'1d ago',read:true}]
export const REVIEWS=[{id:'BCA002',name:'Neha Singh',q:'Q2',ai:6,max:10,conf:74},{id:'BCA005',name:'Karan Mehta',q:'Q4',ai:5,max:10,conf:68},{id:'CSE012',name:'Dev Malhotra',q:'Q1',ai:3,max:10,conf:61}]
export const grade=p=>p>=85?'A+':p>=75?'A':p>=65?'B':p>=50?'C':p>=40?'D':'F'
