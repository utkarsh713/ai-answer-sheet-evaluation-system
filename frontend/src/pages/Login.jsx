
import { useState } from 'react';
import { useNavigate, Navigate } from 'react-router-dom';
import {
  Eye,
  EyeOff,
  ShieldCheck,
  Shield,
  GraduationCap,
  Users,
} from 'lucide-react';
import { useStore } from '../data/store';
import { useToast, Field } from '../components/common/ui';

const ROLES = [
  ['admin', 'Admin', Shield],
  ['faculty', 'Faculty', Users],
  ['student', 'Student', GraduationCap],
];

export default function Login() {
  const { role, login, authReady } = useStore();
  const nav = useNavigate();
  const toast = useToast();

  const [r, setR] = useState('admin');
  const [email, setEmail] = useState('');
  const [pw, setPw] = useState('');
  const [show, setShow] = useState(false);
  const [err, setErr] = useState({});
  const [loading, setLoading] = useState(false);
if (!authReady) {
  return <div className="login">Verifying session...</div>;
}
  if (role) return <Navigate to="/dashboard" replace />;

  const pick = (x) => {
    setR(x[0]);
    setErr({});
  };

  const submit = async (e) => {
    e.preventDefault();

    const errors = {};

    if (!/^\S+@\S+\.\S+$/.test(email)) {
      errors.email = 'Enter a valid email address';
    }

    if (!pw) {
      errors.pw = 'Password is required';
    }

    setErr(errors);
    if (Object.keys(errors).length) return;

    setLoading(true);

    try {
      await login(r, email.trim(), pw);
      toast('Login successful', 'success');
      nav('/dashboard', { replace: true });
    } catch (error) {
      setErr({ server: error.message || 'Login failed. Try again.' });
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="login">
      <section className="login-art">
        <ShieldCheck size={72} />
        <h1>PROMOTE</h1>
        <p>AI Answer Sheet Evaluation</p>
        <h2>
          Smart Evaluation
          <br />
          Better Learning
          <br />
          Brighter Futures
        </h2>
      </section>

      <section className="login-form">
        <form onSubmit={submit} noValidate>
          <h2>Welcome Back!</h2>
          <p className="muted">Login to your account</p>

          <div className="seg" role="tablist">
            {ROLES.map((x) => (
              <button
                type="button"
                role="tab"
                aria-selected={r === x[0]}
                key={x[0]}
                className={r === x[0] ? 'on' : ''}
                onClick={() => pick(x)}
              >
                {(() => {
                  const I = x[2];
                  return <I size={14} />;
                })()}
                {' '}
                {x[1]}
              </button>
            ))}
          </div>

          <Field label="Email address" error={err.email}>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              autoComplete="username"
            />
          </Field>

          <Field label="Password" error={err.pw}>
            <div className="pw">
              <input
                type={show ? 'text' : 'password'}
                value={pw}
                onChange={(e) => setPw(e.target.value)}
                autoComplete="current-password"
              />
              <button
                type="button"
                className="icon-btn"
                aria-label={show ? 'Hide password' : 'Show password'}
                onClick={() => setShow(!show)}
              >
                {show ? <EyeOff size={16} /> : <Eye size={16} />}
              </button>
            </div>
          </Field>

          {err.server && (
            <p role="alert" className="error">
              {err.server}
            </p>
          )}

          <button className="btn primary block" disabled={loading}>
            {loading ? 'Signing in...' : 'Login'}
          </button>
        </form>
      </section>
    </div>
  );
}
