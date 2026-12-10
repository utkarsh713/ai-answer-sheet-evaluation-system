import { useState } from 'react';
import { Link } from 'react-router-dom';
import {
  PageHeader,
  EmptyState,
  useToast,
} from '../components/common/ui';
import { useStore } from '../data/store';

export function Notifications() {
  const {
    notifs,
    markNotificationRead,
    markAllNotificationsRead,
  } = useStore();

  const toast = useToast();
  const [busy, setBusy] = useState(false);

  const unread = notifs.filter((item) => !item.read).length;

  const handleMarkAllRead = async () => {
    if (!unread || busy) return;

    setBusy(true);
    try {
      await markAllNotificationsRead();
      toast('All notifications marked as read', 'success');
    } catch (error) {
      toast(error.message || 'Could not update notifications', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleNotificationClick = async (notification) => {
    if (notification.read || busy) return;

    setBusy(true);
    try {
      await markNotificationRead(notification.id);
    } catch (error) {
      toast(error.message || 'Could not update notification', 'error');
    } finally {
      setBusy(false);
    }
  };

  const formatDate = (value) => {
    if (!value) return 'Recently';

    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return 'Recently';

    return date.toLocaleString();
  };

  return (
    <>
      <PageHeader title="Notifications">
        <button
          className="btn ghost"
          onClick={handleMarkAllRead}
          disabled={!unread || busy}
        >
          Mark all read
        </button>
      </PageHeader>

      <div className="card">
        {notifs.length ? (
          <ul className="activity">
            {notifs.map((notification) => (
              <li
                key={notification.id}
                onClick={() => handleNotificationClick(notification)}
                onKeyDown={(event) => {
                  if (event.key === 'Enter' || event.key === ' ') {
                    event.preventDefault();
                    handleNotificationClick(notification);
                  }
                }}
                role="button"
                tabIndex={notification.read ? -1 : 0}
                aria-label={`${notification.message}, ${notification.read ? 'read' : 'unread'}`}
                style={{
                  fontWeight: notification.read ? 400 : 700,
                  cursor: notification.read ? 'default' : 'pointer',
                }}
              >
                {notification.message}
                <small className="muted">
                  {' · '}{formatDate(notification.createdAt)}
                </small>
                {!notification.read && (
                  <small className="muted"> · Unread</small>
                )}
              </li>
            ))}
          </ul>
        ) : (
          <EmptyState title="You're all caught up" />
        )}
      </div>
    </>
  );
}

export function Settings() {
  return (
    <>
      <PageHeader title="Settings" />

      <div className="card" style={{ maxWidth: 560 }}>
        <h3>Account preferences</h3>
        <p className="muted">
          Your account and access are managed securely by the PROMOTE backend.
        </p>

        <div className="row" style={{ padding: '12px 0' }}>
          <strong>Result publication</strong>
        </div>

        <p>
          Every result requires faculty review and approval before publication.
          Automatic result publishing is not enabled.
        </p>

        <div className="row" style={{ padding: '12px 0' }}>
          <strong>Notifications</strong>
        </div>

        <p>
          Notifications are stored against your account and can be marked as
          read from the Notifications page.
        </p>
      </div>
    </>
  );
}

export const NotFound = () => (
  <div className="card" style={{ maxWidth: 520 }}>
    <EmptyState title="404 — Page not found">
      <Link className="btn primary" to="/dashboard">
        Back to dashboard
      </Link>
    </EmptyState>
  </div>
);