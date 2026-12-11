import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import ConfirmDialog from '../ConfirmDialog';
import { I18nProvider } from '../../i18n/I18nProvider';

const onConfirm = jest.fn();
const onCancel = jest.fn();

const dialog = (props: { busy?: boolean; error?: string } = {}) => (
  <I18nProvider>
    <ConfirmDialog
      title="Delete it?"
      confirmLabel="Delete"
      busyLabel="Deleting..."
      busy={props.busy ?? false}
      error={props.error ?? null}
      onConfirm={onConfirm}
      onCancel={onCancel}
    >
      It cannot be undone.
    </ConfirmDialog>
  </I18nProvider>
);

describe('ConfirmDialog', () => {
  beforeEach(() => jest.resetAllMocks());
  afterEach(() => localStorage.clear());

  it('starts on Cancel and keeps the focus inside', async () => {
    const user = userEvent.setup();
    render(dialog());

    expect(screen.getByRole('dialog', { name: 'Delete it?' })).toHaveAccessibleDescription('It cannot be undone.');
    expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus();
    await user.tab();
    expect(screen.getByRole('button', { name: 'Delete' })).toHaveFocus();
    await user.tab();
    expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus();
  });

  it('keeps the focus inside after a click on its text', async () => {
    const user = userEvent.setup();
    render(
      <>
        <button type="button">Behind</button>
        {dialog()}
      </>
    );

    await user.click(screen.getByText('It cannot be undone.'));
    await user.tab({ shift: true });

    expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus();
  });

  it('cancels with Escape, Cancel or a click outside', async () => {
    const user = userEvent.setup();
    const { container } = render(dialog());

    await user.keyboard('{Escape}');
    await user.click(screen.getByRole('button', { name: 'Cancel' }));
    await user.click(container.querySelector('.share-backdrop-close') as HTMLElement);

    expect(onCancel).toHaveBeenCalledTimes(3);
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it('confirms with its button', async () => {
    const user = userEvent.setup();
    render(dialog());

    await user.click(screen.getByRole('button', { name: 'Delete' }));

    expect(onConfirm).toHaveBeenCalledTimes(1);
  });

  it('cannot be closed nor confirmed again while the action runs', async () => {
    const user = userEvent.setup();
    render(dialog({ busy: true }));

    await user.click(screen.getByRole('button', { name: 'Deleting...' }));
    await user.click(screen.getByRole('button', { name: 'Cancel' }));
    await user.keyboard('{Escape}');

    expect(onConfirm).not.toHaveBeenCalled();
    expect(onCancel).not.toHaveBeenCalled();
  });

  it('shows why the action failed', () => {
    render(dialog({ error: 'No connection' }));

    expect(screen.getByRole('alert')).toHaveTextContent('No connection');
  });

  it('is shown in Catalan', () => {
    localStorage.setItem('protube.language', 'ca');
    render(dialog());

    expect(screen.getByRole('button', { name: 'Cancel·la' })).toBeInTheDocument();
  });
});
