
import { useState, useEffect, useRef } from 'react';
import {
  NavLink,
  Outlet,
  Link,
  useLocation,
  useNavigate,
  Navigate,
} from 'react-router-dom';

import {
  LayoutDashboard,
  FileText,
  FileUp,
  Files,
  Cpu,
  ClipboardList,
  BarChart3,
  Users,
  GraduationCap,
  Building2,
  Bell,
  Settings,
  UserCircle,
  LogOut,
  Menu,
  ChevronLeft,
  ShieldCheck,
  ChevronDown,
  ListChecks,
  Award,
} from 'lucide-react';

import { useStore } from '../../data/store';
import { SearchInput, useToast } from '../common/ui';

// Sidebar navigation for each user role
const NAV = {
  admin: [
    ['/dashboard', 'Dashboard', LayoutDashboard],
    ['/exams', 'Exams', FileText],
    ['/uploaded-records', 'Uploaded Records', ClipboardList],
    ['/question-papers', 'Question Papers', FileUp],
    ['/answer-sheets', 'Answer Sheets', Files],
    ['/evaluation', 'Evaluation', Cpu],
    ['/results', 'Results', ClipboardList],
    ['/analytics', 'Analytics', BarChart3],
    ['/students', 'Students', Users],
    ['/faculty', 'Faculty', GraduationCap],
    ['/departments', 'Academic Management', Building2],
    ['/notifications', 'Notifications', Bell],
    ['/settings', 'Settings', Settings],
  ],

  faculty: [
    ['/dashboard', 'Dashboard', LayoutDashboard],
    ['/review', 'Review Queue', ListChecks],
    ['/results', 'Results', ClipboardList],
    ['/analytics', 'Analytics', BarChart3],
    ['/notifications', 'Notifications', Bell],
    ['/settings', 'Settings', Settings],
  ],

  student: [
    ['/dashboard', 'Dashboard', LayoutDashboard],
    ['/student-exams', 'Exams', FileText],
    ['/my-results', 'My Results', Award],
    ['/profile', 'Profile', UserCircle],
    ['/notifications', 'Notifications', Bell],
  ],
};

// Application brand
export const Brand = ({ small }) => (
  <div className="brand">
    <ShieldCheck size={small ? 26 : 34} />

    <div>
      <b>PROMOTE</b>

      {!small && (
        <small>AI Answer Sheet Evaluation</small>
      )}
    </div>
  </div>
);

export default function Layout() {
  const { role, logout, notifs, authReady } = useStore();

  const nav = useNavigate();
  const loc = useLocation();
  const toast = useToast();

  const [collapsed, setCollapsed] = useState(false);
  const [open, setOpen] = useState(false);
  const [menu, setMenu] = useState(false);
  const [q, setQ] = useState('');

  const ref = useRef(null);

  // Close menus when route changes
  useEffect(() => {
    setOpen(false);
    setMenu(false);
  }, [loc.pathname]);

  // Close profile dropdown when clicking outside
  useEffect(() => {
    const handleOutsideClick = (event) => {
      if (
        ref.current &&
        !ref.current.contains(event.target)
      ) {
        setMenu(false);
      }
    };

    document.addEventListener('mousedown', handleOutsideClick);

    return () => {
      document.removeEventListener(
        'mousedown',
        handleOutsideClick
      );
    };
  }, []);
if (!authReady) {
  return <div className="content">Verifying session...</div>;
}
  // Validate frontend session role
  if (!role || !NAV[role]) {
    return <Navigate to="/login" replace />;
  }

  const crumbs = loc.pathname
    .split('/')
    .filter(Boolean);

  const unread = (notifs || []).filter(
    (notification) => !notification.read
  ).length;

  const label = {
    admin: 'Admin',
    faculty: 'Faculty',
    student: 'Student',
  }[role];

  const handleLogout = async () => {
    await logout();

    setMenu(false);
    nav('/login', { replace: true });

    toast('Logged out successfully', 'success');
  };

  return (
    <div
      className={`shell ${
        collapsed ? 'collapsed' : ''
      } ${open ? 'mobile-open' : ''}`}
    >
      {/* Sidebar */}
      <aside
        className="sidebar"
        aria-label="Main navigation"
      >
        <div className="side-top">
          <Brand small={collapsed} />

          <button
            className="icon-btn desk"
            aria-label="Collapse sidebar"
            onClick={() => setCollapsed(!collapsed)}
          >
            <ChevronLeft
              size={18}
              style={{
                transform: collapsed
                  ? 'rotate(180deg)'
                  : 'none',
              }}
            />
          </button>
        </div>

        {/* Role-based navigation */}
        <nav>
          {NAV[role].map(([to, title, Icon]) => (
            <NavLink
              key={to}
              to={to}
              title={title}
              className={({ isActive }) =>
                isActive ? 'active' : ''
              }
            >
              <Icon size={18} />
              <span>{title}</span>
            </NavLink>
          ))}
        </nav>

        <div className="side-foot">
          <span className="chip">
            {label}
          </span>
        </div>
      </aside>

      {/* Mobile sidebar background */}
      {open && (
        <div
          className="scrim"
          onClick={() => setOpen(false)}
        />
      )}

      {/* Main content */}
      <div className="main">
        {/* Top navigation */}
        <header className="topbar">
          <button
            className="icon-btn mob"
            aria-label="Open menu"
            onClick={() => setOpen(true)}
          >
            <Menu size={20} />
          </button>

          {/* Search */}
          <form
            className="top-search"
            onSubmit={(event) => {
              event.preventDefault();

              if (role !== 'student') {
                nav(
                  `/results?q=${encodeURIComponent(q)}`
                );
              } else {
                toast(
                  'Student search is not available yet',
                  'info'
                );
              }
            }}
          >
            <SearchInput
              value={q}
              onChange={setQ}
              placeholder="Search students, exams, papers…"
            />
          </form>

          {/* Notifications */}
          <Link
            to="/notifications"
            className="icon-btn bell"
            aria-label="Notifications"
          >
            <Bell size={20} />

            {unread > 0 && (
              <i>{unread}</i>
            )}
          </Link>

          {/* User profile */}
          <div
            className="profile"
            ref={ref}
          >
            <button
              className="pbtn"
              aria-haspopup="menu"
              aria-expanded={menu}
              onClick={() => setMenu(!menu)}
            >
              <span className="avatar">
                {label[0]}
              </span>

              <span className="pname">
                {label}
              </span>

              <ChevronDown size={14} />
            </button>

            {/* Profile dropdown */}
            {menu && (
              <div
                className="dropdown"
                role="menu"
              >
                <Link
                  to={
                    role === 'student'
                      ? '/profile'
                      : '/settings'
                  }
                  role="menuitem"
                >
                  <UserCircle size={15} />

                  {role === 'student'
                    ? 'My Profile'
                    : 'Settings'}
                </Link>

                <button
                  role="menuitem"
                  onClick={handleLogout}
                >
                  <LogOut size={15} />
                  Log out
                </button>
              </div>
            )}
          </div>
        </header>

        {/* Page content */}
        <main className="content">
          {/* Breadcrumb navigation */}
          <nav
            className="crumbs"
            aria-label="Breadcrumb"
          >
            <Link to="/dashboard">
              Home
            </Link>

            {crumbs.map((crumb, index) => (
              <span key={`${crumb}-${index}`}>
                {' / '}

                <span
                  className={
                    index === crumbs.length - 1
                      ? 'cur'
                      : ''
                  }
                >
                  {decodeURIComponent(crumb).replace(
                    /-/g,
                    ' '
                  )}
                </span>
              </span>
            ))}
          </nav>

          {/* Child routes */}
          <Outlet />
        </main>
      </div>
    </div>
  );
}
